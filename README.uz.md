# Uyg'ot — vazifali uyg'otuvchi signal

Eng chuqur uyqudan ham uyg'otish uchun mo'ljallangan Android signal ilovasi.
Ovoz **vazifa bajarilmaguncha** o'chmaydi: ertalabki ish joyini (rakovina,
xojatxona, muzlatgich…) ilova ichidagi kameraga ko'rsatish kerak.

APK: `dist/Uygot.apk` — paket `uz.uygot.alarm`, Android 8.0 (API 26) va undan
yuqorisi.

<p align="center">
  <img src="docs/screenshots/01-ring.png" width="245" alt="Signal ekrani: vazifa kompyuter, mos kelishi 88%">
  &nbsp;
  <img src="docs/screenshots/02-alarms.png" width="245" alt="Signallar ro'yxati">
  &nbsp;
  <img src="docs/screenshots/03-edit.png" width="245" alt="Signalni tahrirlash oynasi">
</p>

<p align="center">
  <sub><b>Chapda:</b> signal ekrani — vazifa <i>kompyuter</i>, mos kelishi 88%, chiziq
  yashil. Ovoz shu holat 0,9 soniya ushlab turilgandagina o'chadi.<br>
  <b>O'rtada:</b> signallar ro'yxati. <b>O'ngda:</b> tahrirlash — takrorlash kunlari,
  namunasi olingan vazifa, tanish qattiqligi, zaxira chiqish muddati.</sub>
</p>

---

## Qanday ishlaydi

**Sozlash (kechqurun, bir marta).** Signal yaratasiz, unga 1–3 ta vazifa
qo'shasiz va har bir vazifa uchun o'sha joyning **3 ta namuna rasmini**
olasiz — har safar biroz boshqa burchakdan.

**Ertalab.** Signal yonadi, ekran o'zi ochiladi, kamera darhol ishga tushadi.
Telefonni o'sha joyga qaratasiz. Ekranda "Mos kelishi: 0…100%" ko'rsatkichi
jonli o'zgaradi. Ko'rsatkich chegaradan oshib **0,9 soniya ushlab turilsa**,
vazifa bajarilgan hisoblanadi. Vazifalar ko'p bo'lsa — keyingisiga o'tadi.
Oxirgisi bajarilganda ovoz o'chadi.

## Tanish qanday amalga oshiriladi

Hech qanday tashqi kutubxona yoki internet yo'q — hammasi telefon ichida.
Har bir kadrdan uch xil "barmoq izi" olinadi:

| Belgi | O'lcham | Nima beradi |
|---|---|---|
| Yorug'lik panjarasi | 32×32 | joyning umumiy shakli |
| Qirra kuchi panjarasi | 16×16 | yorug'likka bog'liq bo'lmagan tuzilma |
| Rang panjaralari (U, V) | 8×8 ×2 | joyni rangi bo'yicha ajratadi |

Taqqoslashda **Pirson korrelyatsiyasi** ishlatiladi. U kadrning o'rtacha
yorug'ligi va kontrastini hisobdan chiqaradi — shuning uchun kechqurun
chiroq yorug'ida olingan namuna ertalabki tabiiy yorug'likda ham tanilaveradi.
Qo'l qaltirashi va kadrning siljishini qoplash uchun −3…+3 katak oralig'ida
eng mos siljish qidiriladi.

Sun'iy sinovda (`tools/MatchTest.java`, 720 ta urinish — yorug'lik 0,55×…1,55×
o'zgargan, kadr ±20 piksel siljigan, shovqin va xiralik qo'shilgan):

```
Bir xil joy  : o'rtacha 0.953   eng past 0.510
Boshqa joy   : o'rtacha 0.202   eng yuqori 0.753
Chegara 0.62 : noto'g'ri rad etish 1.1%,  noto'g'ri qabul 0.3%
```

## Ovozdan qochib bo'lmasligi uchun

| Qochish yo'li | To'siq |
|---|---|
| Tovush tugmalari | bosilishi yutib yuboriladi; tizim tovushi har 0,8 soniyada eng yuqoriga qaytariladi |
| "Orqaga" tugmasi | ishlamaydi |
| "Home" tugmasi | ovoz **xizmat** ichida chalinadi, ilovaga bog'liq emas — to'xtamaydi; qo'riqchi ekranni qaytarib ochadi |
| Ilovani ro'yxatdan surib tashlash | xizmat `START_REDELIVER_INTENT` bilan qayta tiklanadi |
| Telefonni qulflash | signal oynasi qulf ustida ochiladi, ekran o'zi yonadi |
| Qorong'i xona | kadr qorong'i bo'lsa chiroq avtomatik yonadi |
| Kameraga barmoq bosish | tekis kadr rad etiladi (`isBlank`) |

Ovoz ham ataylab yoqimsiz qilingan: ikki tovushli sirena + toq garmonikalar,
9 Hz pulsatsiya; 45 soniyadan keyin ohangsiz ikkinchi tovush qo'shiladi,
90 soniyadan keyin pulsatsiya tezlashadi. Ovoz fayldan emas, o'sha zahoti
hisoblanadi — "ringtone topilmadi" degan holat bo'lmaydi.

**To'xtata olmaydigan narsalar (halol ogohlantirish):** telefonni butunlay
o'chirish, Sozlamalar → Ilovalar → *Majburan to'xtatish*, yoki ilovani
o'chirib tashlash. Bularni hech qanday ilova bloklay olmaydi.

## Zaxira chiqish

Kamera buzilsa yoki joy tanilmay qolsa, ertalab qamalib qolmaslik uchun
belgilangan vaqtdan keyin (standart: 15 daqiqa) **24 belgilik tasodifiy kodni
qo'lda terish** imkoni ochiladi. Bu ham uyg'oqlikni talab qiladi, lekin ishonchli
chiqish yo'li bo'lib qoladi. Tahrirlash oynasida uni **"Yo'q"** qilib
o'chirib qo'yish mumkin — unda faqat kamera orqali chiqiladi.

---

## O'rnatish

1. `dist/Uygot.apk` ni telefonga ko'chiring va oching.
2. "Noma'lum manbalardan o'rnatish"ga ruxsat bering.
3. Ilovani ochib, yuqorida chiqadigan **barcha ruxsat kartochkalarini** bosib
   o'ting — ayniqsa:
   - **Kamera** — vazifani tekshirish uchun shart;
   - **Bildirishnomalar** va **to'liq ekranli signal** — qulflangan ekranda
     signal oynasi o'zi ochilishi uchun;
   - **Boshqa ilovalar ustida ko'rsatish** — signaldan qochib ketilganda
     ekranni qaytarish uchun;
   - **Batareya cheklovini olib tashlash** — ilova uxlatib qo'yilmasligi uchun.
4. Xiaomi / Redmi / Realme / Oppo / Huawei qurilmalarida qo'shimcha ravishda
   ilova sozlamalarida **"Avtomatik ishga tushish" (Autostart)** ni yoqing va
   ilovani "qulflangan" (locked / protected) ro'yxatga qo'shing. Busiz tizim
   signalni o'ldirib qo'yishi mumkin.

## Birinchi marta ishlatish tartibi

1. **+ Yangi signal** → vaqtni tanlang, kunlarni belgilang.
2. **+ Vazifa qo'shish** → tayyor ro'yxatdan tanlang yoki o'zingiz yozing.
3. Kamera ochiladi → o'sha joyga qaratib **3 ta namuna** oling.
4. Har bir vazifa yonidagi **"Sinash"** tugmasini bosing va ko'rsatkich
   yashil bo'lishiga ishonch hosil qiling. *Bu qadamni o'tkazib yubormang.*
5. **"Hozir sinab ko'rish"** bilan butun signalni bir marta tekshirib ko'ring.
6. **Saqlash**.

### Maslahatlar

- Namunani **ertalab qanday yorug'lik bo'lsa, shunga yaqin** sharoitda oling.
  Qorong'i bo'lsa — chiroqni yoqib oling, ertalab ham o'zi yonadi.
- Joyda **o'zgarmaydigan narsa** bo'lsin: rakovina va uning ustidagi oyna,
  muzlatgich ichidagi javonlar. Faqat oq devorni tanlamang — tuzilma kerak.
- Tanimayapti? **"Yumshoq"** qattiqlikka o'ting yoki namunalarni qayta oling.
- Juda oson o'chyaptimi? **"Qattiq"** ga o'ting.

---

## Loyiha tuzilishi

```
AndroidManifest.xml
build.sh                     Gradle'siz qurish (aapt2 → javac → d8 → apksigner)
res/                         ranglar, uslublar, belgilar (layout XML yo'q)
src/uz/uygot/alarm/
  App.java                   bildirishnoma kanali
  Alarm.java  Mission.java   ma'lumot modeli
  Store.java                 saqlash (SharedPreferences + JSON)
  Scheduler.java             AlarmManager.setAlarmClock
  AlarmReceiver.java         signal vaqti kelganda
  BootReceiver.java          o'chib-yonganda tiklash
  AlarmService.java          ovoz, tebranish, qo'riqchi
  Siren.java                 to'lqin shaklini hisoblab chaladi
  Descriptor.java            kadr barmoq izi va taqqoslash
  CameraMatcher.java         Camera2 + kadr tahlili
  AspectTextureView.java     nisbatni saqlovchi ko'rinish
  RingActivity.java          signal ekrani
  MainActivity.java          ro'yxat va ruxsatlar
  EditActivity.java          tahrirlash
  CaptureActivity.java       namuna olish / sinash
  Ui.java                    ko'rinish yordamchilari
tools/
  MatchTest.java             taqqoslash sinovi (JVM)
  SchedTest.java             jadval sinovi (JVM)
  make_icons.py  add_dex.py
```

## Qayta qurish

```bash
bash build.sh          # -> dist/Uygot.apk
bash tools/run-tests.sh
```

**Talablar:** JDK 17, `android.jar` (API 35), build-tools r35 va **Python 3**
(`tools/add_dex.py` uchun). Yo'llar `build.sh` ning boshida ko'rsatilgan —
boshqa mashinada `SDK` o'zgaruvchisini o'zgartiring. Python boshqa joyda
bo'lsa: `PYTHON=/path/to/python bash build.sh`.

### Imzo kaliti haqida

`keystore/` papkasi `.gitignore` da — **imzo kaliti bu repozitoriyda yo'q**.
Klon qilib `build.sh` ni ishga tushirsangiz, u sizga *yangi* kalit yaratadi.
Shuning uchun:

- o'zingiz qurgan APK `dist/Uygot.apk` dagi tayyor APK ustidan o'rnatilmaydi —
  avval eskisini o'chirish kerak;
- o'z kalitingizni yaratgach, uni **saqlab qo'ying**: keyingi versiyalarni
  shu kalit bilan imzolamasangiz, yangilanish o'rnatilmaydi.

Parolni `UYGOT_KS_PASS` muhit o'zgaruvchisi bilan berish mumkin.
