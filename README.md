# YagiAlign 4G Pro — Android

Proyecto Android para ejecutar YagiAlign dentro de una aplicación APK. No requiere Google Maps, Google Cloud ni una clave API.

## Crear la APK desde GitHub (sin Android Studio)

1. Descarga este ZIP y **extrae todo su contenido**.
2. Abre la carpeta extraída `YagiAlign_4G_Pro_Android`. Dentro debes ver directamente `app`, `.github`, `build.gradle` y `settings.gradle`.
3. En GitHub crea un repositorio nuevo (por ejemplo `YagiAlign-4G-Pro`).
4. Entra al repositorio y pulsa **Add file → Upload files**.
5. Arrastra al repositorio **el contenido de la carpeta** `YagiAlign_4G_Pro_Android`, no la carpeta contenedora ni el ZIP. Deben quedar `app/`, `.github/`, `build.gradle`, `settings.gradle`, `gradle.properties` y `README.md` en la raíz.
6. Pulsa **Commit changes**.
7. Abre la pestaña **Actions**. Si GitHub pide habilitar Actions, acepta.
8. Selecciona **Build YagiAlign APK**. Si no aparece una ejecución, abre el workflow y pulsa **Run workflow**.
9. Espera a que el trabajo termine con un visto verde. Entra en la ejecución y baja hasta **Artifacts**.
10. Descarga `YagiAlign-4G-Pro-debug-apk`, descomprime ese archivo y encontrarás `app-debug.apk`.
11. Pasa `app-debug.apk` al teléfono, ábrelo y permite la instalación desde esa fuente si Android lo solicita.

**Importante:** no busques la APK dentro de los archivos del repositorio. GitHub la genera al terminar Actions y la publica en Artifacts. Si la ejecución aparece roja, abre el trabajo y copia el primer error rojo del registro.

## Funciones y dependencias

- Brújula mediante el sensor de rotación del teléfono, con ajuste para la orientación de pantalla.
- Puente Android para vibrar al entrar en la zona de alineación.
- GPS mediante permisos de ubicación Android y WebView.
- Mapa Leaflet con vista satelital Esri y callejero OpenStreetMap, sin API key.
- El mapa necesita Internet para descargar Leaflet y las imágenes cartográficas. El resto de funciones principales y las radiobases guardadas no requieren Google Maps.
- Inventario nativo de celdas LTE/5G NR/WCDMA/GSM/CDMA expuestas por el módem: celda registrada y celdas vecinas disponibles, Cell ID/NCI, PCI, TAC, EARFCN/NRARFCN y métricas de señal cuando el dispositivo las informa.
- Solicitud de actualización de CellInfo y lectura de caché con intervalo conservador; Android limita la frecuencia y puede devolver datos almacenados o ninguna celda vecina.
- Historial local de mediciones GPS con tecnología, identificador de celda y RSRP/RSRQ/SINR; el mapa dibuja los puntos de medición y el recorrido.
- Las coordenadas de las mediciones son la ubicación del teléfono al medir, NO la ubicación física de la torre. La ubicación de radiobase requiere una base externa de celdas (por ejemplo OpenCellID) y puede no existir para todos los Cell ID.
- Las métricas y celdas dependen del dispositivo, módem, operador, permisos y políticas Android; no se inventan datos cuando Android no los entrega.

## Diagnóstico rápido

- **Mapa vacío:** activa Internet y vuelve a abrirlo. Si no aparece, el mapa mostrará un mensaje en vez de quedarse en blanco.
- **Brújula sin lectura:** concede permisos, pulsa Activar Brújula y calibra moviendo el teléfono en forma de ocho. Algunos teléfonos no tienen magnetómetro o pueden sufrir interferencia cerca de estructuras metálicas/antenas.
- **No vibra:** verifica que la vibración del teléfono no esté desactivada. La APK usa el servicio de vibración Android; en la versión web depende del soporte del navegador.
- **Actions falla:** abre el registro y revisa el primer error. No cambies versiones de Gradle al azar.

## Medición celular y mapa

La pestaña GPS muestra el inventario de celdas que Android permite consultar. La pestaña Mapa muestra las radiobases que el usuario haya guardado y el recorrido de mediciones GPS con ventanas informativas. Los colores del recorrido son una referencia de RSRP (verde ≥ -90 dBm, amarillo ≥ -105 dBm, rojo por debajo de -105 dBm; azul cuando no hay RSRP). Estos puntos representan dónde se midió la señal, no torres físicas.

Android 10 o posterior puede devolver `CellInfo` en caché y limitar las solicitudes de actualización; por eso la aplicación solicita actualizaciones, pero no puede obligar al módem a revelar todas las celdas ni garantizar detección continua.

## Estado de validación

Este paquete contiene correcciones de integración y un workflow de compilación. La compilación final y las pruebas físicas de GPS, brújula, vibración, inventario de celdas y mapa deben confirmarse en GitHub Actions y en el teléfono Android. Este entorno no dispone de Gradle/SDK Android para certificar una compilación local. No se presenta como una APK ya compilada ni como una prueba física completada.


## Compilación automática en GitHub

Cada cambio en la rama `main` ejecuta el flujo de trabajo de Android. El APK de depuración queda disponible en la sección **Acciones** como artefacto `YagiAlign-4G-Pro-debug`. También se puede ejecutar manualmente desde **Acciones**.
