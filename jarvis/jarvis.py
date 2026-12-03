#!/usr/bin/env python3
"""
JARVIS - API key gerektirmeyen kişisel asistan.

Nasıl çalışır?
  API key kullanmaz. Bilgisayarınızda Claude hesabınızla giriş yapılmış
  `claude` (Claude Code CLI) komutunu çağırır; ücreti aboneliğiniz karşılar.

Modlar:
  local (varsayılan) : Promptu bilgisayarınızdaki Claude Code'a gönderir.
                       Her zaman AYNI sohbete devam eder (oturum kimliği
                       ~/.jarvis_session dosyasında saklanır), dosyalarınıza
                       ve komut satırına erişebilir, cevabı sesli okur.
  web                : Claude sohbetini tarayıcıda açar ve promptu panoya
                       kopyalar; yapıştırıp göndermeniz yeterli.

Kullanım:
  python jarvis.py                 # yazarak konuş
  python jarvis.py --voice         # sesle konuş ("Jarvis, ..." diye başla)
  python jarvis.py --mode web      # promptları web sohbetinde aç
  python jarvis.py "masaüstümdeki dosyaları listele"   # tek seferlik
"""

import argparse
import json
import os
import shutil
import subprocess
import sys
import webbrowser
from pathlib import Path

SESSION_FILE = Path.home() / ".jarvis_session"
WAKE_WORDS = ("jarvis", "carvis", "jarvıs", "cervis")

# Web modunda açılacak sohbet. Kendi sohbet linkinizi JARVIS_CHAT_URL ile verin.
CHAT_URL = os.environ.get("JARVIS_CHAT_URL", "https://claude.ai/new")

SYSTEM_HINT = (
    "Sen JARVIS'sin: kullanıcının bilgisayarındaki kişisel asistanı. "
    "Türkçe, kısa ve net cevap ver; cevapların sesli okunacak, "
    "o yüzden markdown tablo/kod bloğu kullanma, gerekmedikçe uzun yazma."
)


# ---------------------------------------------------------------- ses (opsiyonel)
class Speaker:
    def __init__(self, enabled: bool):
        self.engine = None
        if not enabled:
            return
        try:
            import pyttsx3  # çevrimdışı çalışır, key gerekmez

            self.engine = pyttsx3.init()
            for v in self.engine.getProperty("voices"):
                if "tr" in (v.id + str(v.languages)).lower():
                    self.engine.setProperty("voice", v.id)
                    break
        except Exception as e:  # pyttsx3 yoksa sessiz devam
            print(f"(Sesli okuma kapalı: {e})")

    def say(self, text: str):
        if self.engine:
            self.engine.say(text[:1500])
            self.engine.runAndWait()


class Listener:
    """Mikrofonu dinler. SpeechRecognition'ın ücretsiz Google tanıyıcısını
    kullanır; sizden bir API key istemez."""

    def __init__(self):
        import speech_recognition as sr

        self.sr = sr
        self.rec = sr.Recognizer()
        self.mic = sr.Microphone()
        with self.mic as src:
            self.rec.adjust_for_ambient_noise(src, duration=1)

    def listen(self) -> str:
        with self.mic as src:
            audio = self.rec.listen(src, phrase_time_limit=15)
        try:
            return self.rec.recognize_google(audio, language="tr-TR")
        except (self.sr.UnknownValueError, self.sr.RequestError):
            return ""


# ---------------------------------------------------------------- beyin
def ask_claude(prompt: str, workdir: str, extra_args: list[str]) -> str:
    claude = shutil.which("claude")
    if not claude:
        return ("Claude Code bulunamadı. Kurun: npm install -g @anthropic-ai/claude-code "
                "sonra bir kez 'claude' yazıp hesabınızla giriş yapın.")

    cmd = [claude, "-p", prompt, "--output-format", "json",
           "--append-system-prompt", SYSTEM_HINT, *extra_args]
    session_id = SESSION_FILE.read_text().strip() if SESSION_FILE.exists() else ""
    if session_id:
        cmd += ["--resume", session_id]

    try:
        out = subprocess.run(cmd, cwd=workdir, capture_output=True, text=True, timeout=900)
    except subprocess.TimeoutExpired:
        return "İstek zaman aşımına uğradı."

    if out.returncode != 0 and session_id and "session" in (out.stderr + out.stdout).lower():
        # Eski oturum bulunamadıysa yeni sohbet başlat
        SESSION_FILE.unlink(missing_ok=True)
        return ask_claude(prompt, workdir, extra_args)

    try:
        data = json.loads(out.stdout)
    except json.JSONDecodeError:
        return (out.stdout or out.stderr or "Cevap alınamadı.").strip()

    if data.get("session_id"):
        SESSION_FILE.write_text(data["session_id"])
    return (data.get("result") or "").strip() or "Boş cevap geldi."


def open_in_web(prompt: str) -> str:
    copied = False
    try:
        import pyperclip

        pyperclip.copy(prompt)
        copied = True
    except Exception:
        pass
    webbrowser.open(CHAT_URL)
    return ("Sohbet açıldı, prompt panoya kopyalandı; yapıştırıp gönderin."
            if copied else f"Sohbet açıldı. Promptunuz: {prompt}")


# ---------------------------------------------------------------- döngü
def handle(text: str, args, speaker: Speaker) -> bool:
    t = text.strip()
    low = t.lower()
    if not t:
        return True
    if low in ("çıkış", "cikis", "exit", "quit", "kapat"):
        speaker.say("Görüşmek üzere.")
        return False
    if low in ("yeni sohbet", "sıfırla", "reset"):
        SESSION_FILE.unlink(missing_ok=True)
        print("JARVIS: Yeni sohbet başlatıldı.")
        speaker.say("Yeni sohbet başlattım.")
        return True
    if low.startswith("web "):          # tek seferlik web modu
        reply = open_in_web(t[4:])
    elif args.mode == "web":
        reply = open_in_web(t)
    else:
        print("JARVIS düşünüyor...")
        reply = ask_claude(t, args.dir, args.claude_args)
    print(f"\nJARVIS: {reply}\n")
    speaker.say(reply)
    return True


def strip_wake_word(text: str) -> str | None:
    low = text.lower().strip()
    for w in WAKE_WORDS:
        if low.startswith(w):
            return text[len(w):].lstrip(" ,.!:")
    return None


def main():
    p = argparse.ArgumentParser(description="JARVIS - API key'siz asistan")
    p.add_argument("prompt", nargs="*", help="Tek seferlik prompt")
    p.add_argument("--mode", choices=["local", "web"], default="local")
    p.add_argument("--voice", action="store_true", help="Mikrofonla dinle")
    p.add_argument("--mute", action="store_true", help="Cevapları sesli okuma")
    p.add_argument("--dir", default=str(Path.home()),
                   help="Jarvis'in çalışacağı klasör (varsayılan: ev klasörü)")
    p.add_argument("--full-access", action="store_true",
                   help="Dosya düzenleme/komut çalıştırma izinlerini otomatik onayla")
    args = p.parse_args()

    args.claude_args = []
    if args.full_access:
        args.claude_args += ["--permission-mode", "acceptEdits",
                             "--allowedTools", "Bash", "Read", "Edit", "Write",
                             "Glob", "Grep", "WebSearch", "WebFetch"]

    speaker = Speaker(enabled=not args.mute)

    if args.prompt:
        handle(" ".join(args.prompt), args, speaker)
        return

    print("JARVIS hazır. 'yeni sohbet' = sıfırla, 'web <prompt>' = tarayıcıda aç, 'çıkış' = kapat.")
    speaker.say("Jarvis hazır.")

    if args.voice:
        try:
            listener = Listener()
        except Exception as e:
            sys.exit(f"Mikrofon başlatılamadı: {e}\n pip install SpeechRecognition pyaudio")
        print("Dinliyorum... ('Jarvis, ...' diye başlayın)")
        while True:
            heard = listener.listen()
            if not heard:
                continue
            cmd = strip_wake_word(heard)
            if cmd is None:
                continue
            print(f"Siz: {cmd}")
            if not handle(cmd, args, speaker):
                break
    else:
        while True:
            try:
                text = input("Siz: ")
            except (EOFError, KeyboardInterrupt):
                break
            if not handle(text, args, speaker):
                break


if __name__ == "__main__":
    main()
