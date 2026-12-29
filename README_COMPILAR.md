# Radar Charging HUD (Android / Samsung One UI - Kotlin)

Proyecto nativo en **Kotlin** listo para abrir en **Android Studio** o compilar por CLI.

## Nota sobre el Wrapper de Gradle
Este ZIP incluye `gradlew`, `gradlew.bat` y `gradle/wrapper/gradle-wrapper.properties` apuntando a Gradle 8.7. Como el entorno no permite descargar el `.jar` binario de `gradle-wrapper.jar` desde red, si compilas por CLI sin Android Studio:
- Con Gradle 8.x instalado en el sistema: ejecuta `gradle wrapper --gradle-version 8.7` una vez para generar `gradle/wrapper/gradle-wrapper.jar`, y luego `./gradlew assembleDebug` (o `gradlew.bat assembleDebug` en Windows).
- O bien compila directo en **Android Studio** (Build -> Build Bundle(s) / APK(s) -> Build APK(s)).
