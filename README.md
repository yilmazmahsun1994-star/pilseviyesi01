# Pil Koruma

Poco X7 Pro için, pil %95 olunca şarjı kesen Android uygulaması. Pil %90'a inince şarj yeniden başlar.
İki değer de uygulamadan değiştirilebilir. İnternet izni yoktur.

## Root gerekir

Android, normal uygulamalara şarj devresini kapatma yetkisi vermez. Uygulama bunu çekirdeğin şarj
anahtarına (`input_suspend` vb.) yazarak yapar ve bunun için root (Magisk, KernelSU) şarttır.
Root yoksa uygulama yalnızca pili izler. Rootsuz seçenek, telefonun kendi %80 sınırıdır:
**Ayarlar > Pil > Pil koruması**.

## APK

- GitHub: **Actions > APK > son çalışma > PilKoruma-apk** (GitHub'a giriş gerekir)
- Bilgisayarda: `./gradlew assembleDebug` (JDK 17+ ve Android SDK)

Her derleme ortamı farklı bir hata ayıklama anahtarı kullanır. Güncelleme "yüklenmedi" derse
korumayı kapatın, eski sürümü kaldırıp yenisini kurun.

## Kurulum

1. Şarj aletini takın, **Root'u test et ve etkinleştir**'e dokunun ve root iznini verin.
2. **Koruma açık** anahtarını açın.
3. **Otomatik başlatmaya izin ver** ve **Pil kısıtlamasını kaldır** (Kısıtlama yok) adımlarını yapın.
   Yapılmazsa HyperOS uygulamayı arka planda kapatabilir.

Test, bilinen anahtarları tek tek dener ve pil durumu ile akımdan şarjın gerçekten durduğunu doğrular.
Poco X7 Pro'da hangi anahtarın çalıştığı cihazda doğrulanmamıştır; hiçbiri çalışmazsa uygulama
denediklerini listeler.

## Bilinmesi gerekenler

- Şarj kesikken telefon pilden çalışabilir ve "takılı değil" görünebilir.
- Şarj, fişi çekip taksanız bile alt eşiğe kadar kapalı kalır. Hemen açmak için korumayı kapatın.
- Uygulamayı kaldırmadan önce korumayı kapatın. Şarj kapalı kalırsa telefonu yeniden başlatın.
