# MeteoHist 1.0 – nyilvános Android tesztváltozat

A jóváhagyott éves hőmérsékleti naptár Android-alkalmazásban. Bejelentkezés és hozzáférési kulcs nélkül, a már telepített, csak olvasási mobil API-val. Android 8.0 vagy újabb.

A beépített adatkapcsolat: https://script.google.com/macros/s/AKfycbyr8kB9YucwhY1QgY3u88J1PJPcmRIcPNm_rsrrWNWbMVlArGA0sFNcfVx1yarAQCKK/exec

A már beállított Apps Script projektet nem kell módosítani. A MobileApi könyvtár csak konfigurálatlan referenciaforrás, nem része az APK-nak. A Google-táblázat maradjon privát. A publikus API használata az üzemeltető Google-kvótáit terheli.

## Fordítás

Java 17, Android SDK 35, Gradle 8.9, Android Gradle Plugin 8.7.3. A ZIP teljes kicsomagolt tartalma kerüljön egy GitHub-tároló gyökérkönyvtárába, a `.github/workflows/build.yml` rejtett könyvtárat is beleértve. A main ágra feltöltés automatikusan indítja a fordítást, vagy Actions → MeteoHist Android → Run workflow.

Siker esetén: Actions → futás → Artifacts → MeteoHist-APK → app-debug.apk.

Helyben: `gradle --no-daemon :app:assembleDebug`.

Ez tesztfordítás debug aláírással. Tartós frissítésekhez állandó aláírókulcs szükséges. A jelenlegi környezetben az Android SDK és a Gradle nem elérhető, az éles végpont hálózati ellenőrzése sem sikerült; a fordítás és a telefonos teszt még hátravan.
