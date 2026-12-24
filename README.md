# Nimbo

Tu nube personal en un teléfono, tablet o computadora que ya tienes. Conecta memorias USB, tarjetas SD y discos duros, y entra desde la app o desde cualquier navegador.

**Hecho por LaloCF.** Versión 0.1.0, primera de prueba.

## Lo que hace

- **Todo en un lugar:** Mi nube y los discos que conectes, con fotos por fecha, música, videos, editor de texto y código, búsqueda, papelera y ZIP.
- **Se muda sin perder nada:** la nube no es el dispositivo. Va cifrada en cada disco: lo conectas en otro, escribes tu contraseña y sigue igual. También puedes tener un **relevo** siempre sincronizado que toma el mando con un botón.
- **Solo tú:** contraseña, conexión cifrada, freno a intentos, lista de dispositivos con acceso y aprobación opcional de cada uno nuevo.
- **Ligera:** sin publicidad ni servicios de terceros, y se adapta a equipos de gama baja.

## Instalar

1. Baja el APK de **Actions → Compilar APK → Artifacts → `Nimbo-apk`**.
2. Ábrela y elige qué será ese dispositivo: la nube, un cliente o el relevo.
3. En otro dispositivo, entra a `http://nimbo.local:4848` o a la dirección que muestra **Conectar otro dispositivo**.

En una computadora con Java 17 o más nuevo: `java -jar Nimbo-compu.jar`.

## Límites

- Android 11 o más nuevo para escribir en USB y SD. En Android 8 a 10 esos discos quedan de solo lectura.
- El sistema decide qué formatos lee. FAT32 y exFAT son los más seguros; NTFS depende del teléfono.
- Desde fuera de casa hace falta Tailscale en los dos dispositivos.

## Cómo está hecho

| Carpeta | Qué es |
|---|---|
| `core/` | El motor en Kotlin, sin dependencias: servidor web, archivos, discos, cifrado y mudanza. Dentro va la interfaz web |
| `app/` | La app de Android |
| `escritorio/` | El mismo motor para computadora |
| `pruebas/` | Tres dispositivos en una red virtual, y recorrido en Android virtual |

Letras Gabarito y Onest (SIL OFL 1.1). Códigos QR con qrcode-generator de Kazuhiko Arase (MIT).
