GAME LIMITER v2 - Android (parol himoyasi bilan)

APK'ni Android Studio'siz, GitHub orqali yig'ish (bir martalik, ~10 daqiqa, kompyuter kerak):

1) github.com da bepul akkaunt oching va yangi repository yarating (New repository, nomi: game-limiter).
2) Shu zipni kompyuterda oching. "Add file > Upload files" ni bosing va papka ichidagi HAMMA narsani
   (app papkasi, .github papkasi, build.gradle, settings.gradle, gradle.properties) sudrab tashlang.
   Eslatma: .github papkasi yuklanmasa, "Add file > Create new file" da nomiga
   .github/workflows/build.yml deb yozib, build.yml ichidagi matnni nusxalab qo'ying.
3) "Commit changes" ni bosing.
4) Repository'dagi "Actions" bo'limiga kiring. "Build APK" ishi 3-5 daqiqada tugaydi (yashil belgi).
5) Repository bosh sahifasida o'ngdagi "Releases" ga kiring va "app-debug.apk" ni telefonga yuklab oling
   (yoki o'sha linkni telefonda oching).
6) Telefonda APK'ni oching va "Noma'lum manbalardan o'rnatishga ruxsat"ni bering. O'rnating.

Birinchi marta ishga tushirish:
1) Game Limiter ilovasini oching va parol (4-8 raqam) o'rnating.
2) "Himoyani yoqish" -> Game Limiter -> YOQISH (Maxsus imkoniyatlar).
3) Vivo: iManager > Ilovalar boshqaruvi > Avtomatik ishga tushirish, Game Limiter'ni yoqing.
   Batareya sozlamalarida Game Limiter uchun "Yuqori fon sarfiga ruxsat" bering.
   So'nggi ilovalar ro'yxatida Game Limiter'ni qulflang.
4) Digital Wellbeing'dagi eski taymerni (axlat qutisi belgisi) o'chirib tashlang.

Limit: app/src/main/java/com/example/gamelimiter/Guard.kt ichidagi LIMIT_MIN (hozir 90).
Yangi o'yin qo'shish: shu fayldagi EXTRA_GAMES ro'yxatiga paket nomini qo'shing.
