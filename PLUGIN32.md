# Plugin-32 para LainBox: un solo contenedor 32+64

Rama local `plugin-32` sobre `main` (dab39c5). Nada publicado en GitHub.

## Arquitectura actual (verificada en código)

- **Stubs**: `Bcore/src/main/AndroidManifest.xml` declara 50 procesos invitados
  `:p0`..`:p49`, cada uno con 6 componentes stub (`ProxyActivity`,
  `TransparentProxyActivity`, `ProxyService`, `ProxyJobService`,
  `ProxyContentProvider`, `ProxyPendingActivity`): 300 componentes, todos en
  el paquete anfitrión. `ProxyManifest.FREE_COUNT = 50`.
- **Servidor**: proceso `:black` (`@string/black_box_service_name`) con
  `SystemCallProvider` (exported=false), `DaemonService` y
  `ProxyBroadcastReceiver`. `BlackBoxSystem.startup()` levanta los servicios
  virtuales (package/activity/job/user/account/location/notification/root/xposed).
- **IPC**: los clientes piden binders al servidor con
  `ProviderCall.callSafely(ProxyManifest.getBindProvider(), "VM", ...)`
  (`BlackBoxCore.getServiceInternal`); el servidor inicializa cada proceso
  invitado llamando al `ProxyContentProvider` de su slot
  (`<host>.proxy_content_provider_N`, método `_Black_|_init_process_`,
  `BProcessManagerService.initAppProcessL`) y recibe el binder
  `IBActivityThread` del cliente. Después todo es Binder/AIDL.
- **Lanzamiento**: `ActivityStack.startActivityProcess` pide proceso a
  `BProcessManagerService.startProcessLocked` (asigna bpid libre escaneando
  procesos `:pN` en ejecución) y construye el intent sombra hacia
  `ProxyActivity$P<bpid>` del paquete anfitrión. Servicios y jobs igual vía
  `ActiveServices` / `BJobManagerService`.
- **Rechazo ABI**: `BPackageManagerService.installPackageAsUserLocked` rechaza
  con `AbiUtils.isSupport(apk)` (libs nativas del APK vs `Process.is64Bit()`
  del anfitrión) y, al clonar, comparando `primaryCpuAbi` del invitado.
  `NativeUtils.copyNativeLib` extrae solo el ABI del proceso servidor
  (`Build.CPU_ABI`).
- **Datos**: todo bajo `<dataDir del anfitrión>/blackbox/`
  (`BEnvironment.sVirtualRoot` = padre de cacheDir + `/blackbox`):
  `data/app/<pkg>/base.apk`, `data/user/<id>/<pkg>/`, `system/*.conf`,
  `package.conf` por app (parcel de `BPackageSettings`). Externo en
  `getExternalFilesDir("blackbox")`.
- **Tipo de proceso**: `BlackBoxCore.doAttachBaseContext` clasifica por nombre:
  paquete = Main, sufijo `:black` = Server, resto = BAppClient.
  `ClientConfiguration.getHostPackageName()` define el paquete anfitrión que
  usa todo `ProxyManifest` y la búsqueda de servicios.

## Diseño implementado (mínimo viable)

No es la cáscara diminuta de Parallel Space: es el **mismo motor Bcore
compilado en 32 bits** en un segundo paquete cliente. El servidor y los datos
siguen únicos en el principal de 64.

1. **Módulo `:ext32`** (`ext32/`): `applicationId
   com.onebitmonochrome.blacksbbox.ext32`, `abiFilters 'armeabi-v7a'` (el
   proceso nace 32 bits), depende de `:Bcore` (trae los 50×6 stubs y permisos).
   Su `ExtApp` inicializa Bcore reportando como anfitrión el paquete
   **principal**, daemon desactivado. Manifiesto: quita `SystemCallProvider` y
   `DaemonService` (sin segundo servidor) con `tools:node="remove"`.
2. **`sharedUserId` compartido** `com.onebitmonochrome.blacksbbox.shared` en
   `:app` y `:ext32`, misma firma: mismo UID ⇒ ext32 puede leer/escribir el
   `blackbox/` del principal, llamar al `SystemCallProvider` no exportado y
   el servidor puede `killProcess` procesos de ext32.
3. **Enrutado por bpid** (`ProxyManifest`): bpid 0-49 = stubs del principal,
   50-99 = stubs de ext32 (`stubIndex = bpid-50`, `getStubPackage(bpid)`).
   Autoridades de provider, nombre de proceso y clases stub se derivan de ahí.
   Sitios de componente actualizados: `ActivityStack`, `ActiveServices`,
   `BJobManagerService`, pending-intent en `IActivityManagerProxy`, autofill.
4. **Asignación** (`BProcessManagerService`): si el invitado es 32-only,
   asigna bpid en el rango ext32; `parseBPid` reconoce ambos prefijos
   (`<host>:pN` y `<ext32>:pN`).
5. **Instalación** (`BPackageManagerService`, `AbiUtils.is32BitOnly`): en
   anfitrión 64, un APK con nativo solo-32 se acepta si ext32 está instalado
   (también al clonar desde el sistema, vía `primaryCpuAbi`); el flag
   `guest32Bit` se persiste en `BPackageSettings` (cola del parcel, lectura
   compatible con `package.conf` viejos). Splits `.apks`: se elige el split
   armeabi. `CopyExecutor`/`NativeUtils` extraen libs `armeabi-v7a` para
   invitados 32.
6. **Datos compartidos** (`BEnvironment.hostContext()`): en ext32 la raíz
   virtual se resuelve contra el contexto del paquete principal
   (`createPackageContext`), así ambos modos ven el mismo `blackbox/`.

### Qué se comparte y qué no

- Compartido: servidor `:black`, registro de paquetes/usuarios, datos de
  invitados, root virtual y módulos (servicios del servidor), UID real.
- No compartido: procesos (cada invitado corre en su modo), librerías nativas
  del motor (cada APK trae las suyas), permisos concedidos en ajustes del
  sistema (Android los da por paquete: ext32 puede necesitar sus propios
  grants para cámara/micrófono/ubicación de invitados 32).
- Apps Java puras y fat-APK siguen yendo al principal (64), como hoy.

## Cambios por archivo

- `settings.gradle`: `include ':ext32'`.
- `ext32/build.gradle`, `ext32/src/main/AndroidManifest.xml`,
  `ext32/.../ExtApp.java`: módulo nuevo.
- `app/src/main/AndroidManifest.xml`: `sharedUserId`.
- `Bcore/.../proxy/ProxyManifest.java`: rangos bpid y paquete stub.
- `Bcore/.../core/system/BProcessManagerService.java`: asignación/parseo.
- `Bcore/.../core/system/pm/BPackageManagerService.java`: aceptación 32,
  `isExt32Installed()`, `is32BitGuest()`, split armeabi.
- `Bcore/.../core/system/pm/BPackageSettings.java`: flag `guest32Bit`.
- `Bcore/.../core/system/pm/installer/CopyExecutor.java` +
  `Bcore/.../utils/NativeUtils.java`: extracción por ABI del invitado.
- `Bcore/.../utils/AbiUtils.java`: `is32BitOnly()`.
- `Bcore/.../core/env/BEnvironment.java`: raíz virtual del principal.
- `ActivityStack`, `ActiveServices`, `BJobManagerService`,
  `IActivityManagerProxy`, `IAutofillManagerProxy`: componente stub en el
  paquete que toca según bpid.

## Compilación

Intentada en esta sesión, bloqueada por el entorno (no por el código):

- La VM no traía Java ni Android SDK (`java: command not found`,
  `ANDROID_HOME` vacío). Se descargaron Temurin JDK 21.0.13, platform
  android-35, build-tools 35.0.0, NDK 29.0.13846066 y Gradle 8.13 a
  `~/toolchain/` (sdkmanager no pudo con el proxy; paquetes bajados directos
  de dl.google.com).
- Gradle arranca su daemon pero el cliente nunca recibe respuesta:
  `Could not receive a message from the daemon` /
  `Unexpected type tag 109`. Causa raíz verificada: un socket loopback
  Java mínimo (ServerSocket 127.0.0.1 + cliente en el mismo proceso) se
  cuelga en esta VM. Sin loopback no hay daemon de Gradle ni build.
- Por tanto: **ningún APK compilado ni verificado**. Para compilar:
  `./gradlew :app:assembleDebug :ext32:assembleDebug` en una máquina normal
  (JDK 21, SDK 35, NDK 29.0.13846066) e instalar ambos APK firmados con la
  misma clave, instalación limpia.

## Honestidad: probado vs sin probar

- Probado: lectura de código y coherencia del diseño con los puntos de
  enrutado reales; diff acotado (15 archivos + módulo nuevo).
- Sin probar en dispositivo: todo lo demás. Riesgos conocidos:
  1. `sharedUserId` nuevo en el principal: actualizar sobre una instalación
     existente sin sharedUserId puede fallar
     (`INSTALL_FAILED_SHARED_USER_INCOMPATIBLE`) y obligar a reinstalar
     perdiendo el contenedor. Instalación limpia de ambos APK.
  2. `sharedUserId` está deprecado desde API 29; funciona en sideload, pero
     Android 14 puede imponer restricciones no verificadas aquí.
  3. Hooks nativos de Bcore en 32 bits contra Android 14 (la build armeabi-v7a
     ya existía, pero nunca corrió como cliente de otro paquete).
  4. Supuestos `getHostPkg()` restantes (83 usos): se corrigieron los de
     enrutado de stubs; otros (calling package, GMS, media provider) apuntan
     al principal a propósito, pero alguno puede necesitar el paquete real
     del proceso en ext32.
  5. Permisos runtime por paquete en ext32; notificaciones/VPN/Tor del
     principal no se replican en ext32.
  6. Si ext32 no está instalado, las apps 32 se siguen rechazando como hoy
     (mensaje original), y las ya instaladas como 32 no podrán arrancar.
