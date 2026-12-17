# 🔥 Lav Parkuru – Roblox Oyunu

Lavın üzerinde 5 seviyeli bir parkur (obby) oyunu. Harita kodla otomatik kurulur, elle bir şey yapmanıza gerek yok.

## 1. Programları kurun (kendi bilgisayarınızda)
- **Roblox Studio:** https://create.roblox.com/ adresine girin → Roblox hesabınızla giriş yapın → **"Start Creating"** → Roblox Studio'yu indirip kurun (Windows / Mac).
- **Blender (isteğe bağlı, 3D model yapmak için):** https://www.blender.org/download/ adresinden indirip kurun. Bu oyunu oynamak için Blender gerekmez.

## 2. Oyunu Roblox Studio'ya koyun
1. Roblox Studio'yu açın → **Baseplate** şablonunu seçin.
2. Sağdaki **Explorer** panelinde **ServerScriptService**'in üzerine gelin → **+** → **Script**.
3. Açılan script'in içindekileri silin, `LavParkuru.server.lua` dosyasının **tamamını** kopyalayıp yapıştırın.
4. Üstten **Play** (▶) tuşuna basın. Hepsi bu kadar!

## Oyunda neler var?
| Seviye | Engel |
|---|---|
| 1 | Zikzak atlama platformları |
| 2 | Üstüne basınca kaybolan cam platformlar |
| 3 | Dönen lav çubukları (üstünden zıpla!) |
| 4 | Kafes kuleye tırmanma |
| 5 | Dar köprü + inip çıkan lav blokları |
| 🏆 | Bitiş: +25 altın ve tebrik mesajı |

- Yeşil kontrol noktalarına basınca ölünce oradan devam edersiniz.
- Sarı dönen altınları toplayın; skor tablosunda **Seviye** ve **Altın** görünür.
- Lava değmek = yanmak!

## Kendiniz değiştirin
Script'in başındaki `AYAR` ve `RENK` tablolarından hızları, süreleri ve renkleri değiştirebilirsiniz.

## Oyunu yayınlamak
Studio'da **File → Publish to Roblox** ile kaydedin. Sonra oyun ayarlarından herkese açık (Public) yapabilirsiniz.
