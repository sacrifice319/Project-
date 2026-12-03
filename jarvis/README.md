# JARVIS — API key'siz kişisel asistan

API key **kullanmaz**. Bilgisayarınızda Claude hesabınızla giriş yapılmış
`claude` (Claude Code) komutunu kullanır, ücreti Claude aboneliğiniz karşılar.

## Kurulum (bir kere)
```bash
npm install -g @anthropic-ai/claude-code
claude            # açılınca hesabınızla giriş yapın, sonra /exit
pip install -r requirements.txt   # opsiyonel: ses ve pano
```

## Kullanım
```bash
python jarvis.py                  # yazarak konuş
python jarvis.py --voice          # "Jarvis, hava nasıl?" diye sesle konuş
python jarvis.py --full-access    # dosya düzenleme / komut çalıştırmayı otomatik onayla
python jarvis.py --dir ~/Projeler # çalışacağı klasör
python jarvis.py "bugün ne yapmalıyım?"   # tek seferlik
```
Sohbet içi komutlar: `yeni sohbet`, `web <prompt>`, `çıkış`.

Jarvis her zaman **aynı sohbete devam eder** (oturum kimliği `~/.jarvis_session`).
Bu sohbete Claude Code'dan da devam edebilirsiniz: `claude --resume $(cat ~/.jarvis_session)`

## "Buradaki sohbette açılsın" seçenekleri
1. **Bu bulut sohbetini bilgisayara çekmek:** `claude --teleport <oturum-id>`
   Sohbet bilgisayarınızda açılır ve oradan, dosyalarınıza erişerek devam eder.
2. **Bilgisayardaki Jarvis'i telefondaki Claude uygulamasında görmek:**
   `claude --remote-control Jarvis` — yerel oturum Claude uygulamasında görünür,
   telefondan yazdığınız komutlar bilgisayarınızda çalışır.
3. **Web modu:** `JARVIS_CHAT_URL=<sohbet linki> python jarvis.py --mode web`
   Her promptta o sohbeti tarayıcıda açar, promptu panoya kopyalar.

> `--full-access` Jarvis'e bilgisayarınızda dosya değiştirme ve komut çalıştırma
> yetkisi verir; bunu sadece güvendiğiniz klasörde kullanın.
