# Alma: cómo sacar el APK con GitHub (sin instalar nada)

## 1. Crea el repositorio
1. Entra a github.com y crea una cuenta si no tienes.
2. Arriba a la derecha: **+ → New repository**.
3. Nombre: `alma`. Puede ser público o privado. **No** marques "Add a README".
4. **Create repository**.

## 2. Sube los archivos
1. Descomprime `Alma-Android.zip`.
2. En tu repositorio: **"uploading an existing file"** (o Add file → Upload files).
3. Abre la carpeta `Alma-Android` y arrastra **todo lo que hay adentro**, no la carpeta
   misma: `app`, `.github`, `build.gradle.kts`, `settings.gradle.kts`,
   `gradle.properties`, `.gitignore` y `LEEME.md`.
4. Abajo: **Commit changes**.

### ¿Se subió la carpeta `.github`?
Mac y Windows esconden las carpetas que empiezan con punto, y a veces no se suben.
Si en tu repositorio no aparece `.github`:
1. **Add file → Create new file**.
2. En el nombre escribe exactamente: `.github/workflows/compilar-apk.yml`
3. Copia y pega el contenido de ese archivo (está en el zip; ábrelo con el Bloc de notas).
4. **Commit changes**.

Revisa también que `.gitignore` se haya subido. Si no, no pasa nada: es opcional.

## 3. GitHub compila el APK
1. Ve a la pestaña **Actions** de tu repositorio.
2. Verás **"Compilar APK"** corriendo (círculo amarillo). Tarda unos 3 a 6 minutos.
3. Cuando salga la ✅ verde, entra a esa ejecución.
4. Hasta abajo, en **Artifacts**, descarga **Alma-apk** (viene en un .zip).
5. Adentro está `app-debug.apk`.

Si sale una ❌ roja: entra, abre el paso que falló, copia el error y pásaselo a Claude.

Para volver a compilar sin cambiar nada: Actions → Compilar APK → **Run workflow**.
Cada vez que cambies un archivo, GitHub compila un APK nuevo solito.

## 4. Instálalo en tu celular
1. Pasa `app-debug.apk` a tu celular (por WhatsApp contigo mismo, Drive, cable…).
2. Ábrelo. Android te pedirá permitir **"Instalar apps desconocidas"** → permitir.
3. Si Play Protect avisa, toca **"Instalar de todas formas"**. Sale ese aviso porque
   la app no viene de Play Store.
4. Abre Alma → acepta permisos → **✨ Despertar a Alma** → **🔋 Que Android no me duerma**.

## Notas
- **Si habla en inglés:** Ajustes → Idioma → Salida de texto a voz → voz en español.
- **En silencio o vibración no habla**, solo vibra y cambia la carita de la notificación.
- **Xiaomi, Huawei, Oppo, Samsung:** activa "Inicio automático" para Alma o quítala de
  "apps en suspensión".
- **Sensibilidad:** se ajusta con los números de `Sentidos.kt` (`2.5f` = caída,
  `13f` = agitado, `3_000` = milisegundos boca abajo).
- **Archivos principales:** `Sentidos.kt` (sensores), `Alma.kt` (emociones y diario),
  `AlmaService.kt` (segundo plano), `Voz.kt` (voz) y `MainActivity.kt` (pantalla).
