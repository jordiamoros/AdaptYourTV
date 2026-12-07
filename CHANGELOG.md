# Historial de versiones

## 0.3.27 web / 0.4.8 agente — preparación de beta pública
- Configuración HTTPS propia obligatoria al compilar, sin URL de infraestructura del mantenedor.
- Dirección ADB elegida por operador, instalador parametrizado; conserva copia y modo LauncherOnly.
- Conserva Openverse, fundido, LOG y funciones de 0.3.26/0.4.7. Rama privada de preparación; pruebas reales pendientes.

## 0.3.26 web / 0.4.7 agente — Openverse y fundido
- Catálogo Openverse con StockSnap y Flickr, CC0, fotografía horizontal, exclusión por metadatos de ilustraciones y dibujos; sin Wikimedia. Conserva intervalos, límites y reintentos.
- Caché nueva y antirrepetición de 100 imágenes por UUID y hash de URL normalizada; LOG valida UUID Openverse y conserva históricos Commons.
- Conserva fundido de 2 segundos y actualizador con copia de seguridad. Agente: solo incremento de versión.
- Comprobaciones de anclajes y expresiones; API real y compilación Android pendientes.

## Launcher — fundido v1 (web 0.3.25 / agente 0.4.6 sin cambios)
- Fundido cruzado de 2 segundos en Home y reloj, para fondos locales y online; conserva el encuadre y no oscurece entre fotos.
- Libera la capa anterior al terminar y finaliza el fundido al detener la escena o liberar memoria.
- `tools/update-tv.ps1 -LauncherOnly` conserva el agente y realiza la copia de seguridad habitual.
- Compilación y validación física pendientes.

## 0.3.25 web / 0.4.6 agente — selección del catálogo
- Acepta parámetros de consulta y URLs relativas al protocolo de los hosts oficiales, sin permitir otros dominios, credenciales ni redirecciones.
- Filtra dimensiones y JPEG directamente en CirrusSearch, vuelve a empezar los offsets con la nueva consulta y reconoce la URL de licencia CC0.
- Usa original solo si no existe miniatura y las dimensiones y tamaño de descarga cumplen límites.
- Desglosa candidatos descartados por metadatos, licencia, dimensiones, MIME, URL/ID/hash e historial. No incluye datos externos sin sanitizar.
- Pruebas de validación del LOG; API externa inaccesible desde el entorno de desarrollo y compilación pendiente.

## 0.3.24 web / 0.4.5 agente — compatibilidad Wikimedia
- Admite el dominio oficial thumb.wikimedia.org, introducido en la migración de miniaturas de 2026; mantiene validación HTTPS y lista cerrada de hosts.
- Consultas de 20 resultados, reconoce código cc0, admite restricciones vacías y excluye imágenes con motivo de borrado.
- LOG distingue catálogo e imagen, HTTP, falta de candidatos, DNS, TLS, timeout y errores de formato, sin URLs ni datos privados.
- No se ha podido ejecutar una consulta externa real desde este entorno; compilación y prueba física pendientes.

## 0.3.23 web / 0.4.4 agente — catálogo dinámico
- Sustituye seis imágenes fijas por búsquedas CC0 de diez categorías temáticas en Wikimedia Commons.
- Historial compartido de las últimas 100 imágenes descargadas y mostradas; IDs y SHA1, sin acumular archivos.
- Cola local de metadatos, selección de miniaturas JPEG horizontales, pausa ante 429/503 y Retry-After.
- LOG muestra identificador Commons; no registra URL ni contenido de imagen.
- Pendientes compilación Android, respuesta real de API y prueba física.

## 0.3.22 web / 0.4.3 agente — temporización y Bluetooth
- Temporizador propio de comprobación cada 5 segundos mientras Home o reloj están activos; no descarga salvo vencimiento. Reintento de error tras un minuto y diagnóstico sanitizado.
- Botón Bluetooth local en cabecera, estado y activación/desactivación en Android 9, con aviso sobre mandos Bluetooth. Emparejamiento, desconexión y desvinculación mediante ajustes del sistema, según soporte del firmware.
- No usa APIs ocultas, no cambia servicios de Sony ni permisos privilegiados.
- Personalizar TV como primera sección y pantalla inicial; Administración muestra vinculación y última comunicación.
- LOG de 7 días con eventos de sincronización, configuración, confirmación y descargas; sin credenciales ni datos de imágenes. Paginación de 200 eventos con cursor estable y conservación de detalles abiertos. Requiere migración D1 004.
- Pendiente compilación y prueba física.

## 0.3.21 web / 0.4.2 agente — intervalos y salvapantallas
- Corrige pérdida silenciosa del intervalo: mínimo 1 minuto, valida el campo visible, guarda explícitamente el valor y comprueba su lectura posterior.
- Fondos aleatorios del salvapantallas con interruptor e intervalo independientes (15 min por defecto); conserva reloj móvil y oscurecimiento.
- Cachés separadas; descarga solo durante escena activa, descarte de resultado al salir. No cambia el salvapantallas global.
- Pruebas JS de validación y lectura de intervalos, anclajes de ClockScene comprobados; compilación y prueba real pendientes.

## 0.3.20 web / 0.4.1 agente — fondos aleatorios de Internet
- Opción desactivada por defecto, intervalo 15–1440 minutos (60 por defecto); selección CC0 de Wikimedia Commons.
- Parche del launcher reutiliza reproductor y ciclo de vida Home; descarga HTTPS acotada, caché y fallback local, sin servicio nuevo.
- Telemetría de capacidad del launcher y validación de configuración; instalador respalda también reproductor y manifiesto.
- Pendiente compilación y prueba real, URLs de imágenes y compatibilidad exacta del checkout local.

## 0.3.19 web / 0.4.0 agente — monitor de rendimiento
- Numeración diferenciada: el agente inicia la serie 0.4.x (versionCode 14), la web conserva 0.3.x.
- Apartado Rendimiento con procesos visibles, PSS, CPU por núcleo cuando /proc lo permite, importancia, búsqueda y ordenación.
- Muestras cacheadas, máximo 120 procesos, sin privilegios adicionales; valores no accesibles son nulos, no cero.
- Recomendaciones conservadoras a partir de memoria disponible y configuración ambiental; no desactiva aplicaciones.
- Documentación de la fase de administración remota con Shizuku, aún sin integración ni permisos.
- Sintaxis JS, validación de telemetría y ordenación comprobadas. Compilación Android y cobertura real de BRAVIA pendientes.

## 0.3.18 web / 0.3.9 agente — color ambiental dinámico
- Interruptor en Apariencia para la opción nativa ambient_glow de CleanYourTV; conserva el fondo y otras animaciones.
- Agente gestiona ambient_glow en config.json, lo restaura con las copias y comunica el valor del archivo. No requiere parche nuevo del launcher.
- Valor por defecto del launcher conservado (true); opción desactivada para agentes antiguos. Traducción inglesa y ayuda contextual.
- Sintaxis JS, validación de booleanos y compatibilidad por versión comprobadas. Compilación Android y prueba visual pendientes.

## 0.3.17 — etiqueta de inicio automático (solo web)
- Filtro «Con capacidad de inicio automático», con traducción inglesa y aclaración al pasar el ratón. Se mantiene la lógica del filtro.
- Sintaxis JavaScript comprobada; validación visual pendiente.

## 0.3.16 — totales de memoria (solo web)
- RAM y almacenamiento muestran la capacidad total junto al porcentaje libre en la línea secundaria existente.
- Se conserva el CSS y tamaño de las tarjetas. No requiere actualizar agente.
- Sintaxis JS y formato de valores presentes/ausentes comprobados.

## 0.3.15 — interacción del simulador y tarjetas (solo web)
- Clic en aplicación enfoca y muestra su título sobre el dock; clic derecho conserva el menú contextual.
- Menú del fondo con selección de fichero local y guardado mediante el flujo existente.
- «Arrastra para añadir al dock» y selección de destino sin añadir automáticamente.
- Controles de inventario agrupados y acotados, sin desbordamientos de las tarjetas; tamaños adaptables.
- Sintaxis JavaScript comprobada; validación visual y de interacción en navegador pendiente.

## 0.3.14 — interfaz simplificada (solo web)
- Nombre de TV junto a la marca y usuario admin a la derecha.
- Filtro Sistema apagado inicialmente y al limpiar. Un interruptor de estado y botón Todos, independientes por pestaña.
- Sin subtítulos descriptivos ni revisión técnica permanente. Información y receptores en diálogo, sin expandir tarjetas. Se conservan las protecciones ADB.
- Dock: Sustituir por otra app, Mover, Información de la aplicación. Vinculación con código; desvinculación con confirmación sin código.
- Catálogo i18n ampliable, español por defecto y traducción inicial inglesa de controles principales; textos dinámicos y agente pendientes.
- Sintaxis JavaScript, traducción y lógica de estado comprobadas; navegador pendiente.

## 0.3.13 web / 0.3.8 agente y parche launcher
- Cabecera con televisor seleccionado sin desplegable; cinco métricas compactas a todo el ancho, se elimina Configuración de la franja.
- Marca compartida web, favicon, APK, banner y notificación basada en Lucide TV Minimal Play (licencia en docs).
- Copias con tarjetas e iconos; inventario con pestañas de ancho completo y vista compacta cuadrícula/filas.
- Simulador de inicio con dock fijo, desplazamiento, iconos originales/personalizados, arrastre y menú contextual basado en el launcher (información en web, ocultación de accesos).
- Parche del launcher comunica su disposición real y consume un token de orden remoto una sola vez; conserva orden local posterior.
- Necesita actualizar launcher y agente para ordenar cuadrícula y reportar disposición. Simulación aproximada: no captura de pantalla ni banners nativos exactos.
- Sintaxis JS, validación de configuración/telemetría y movimientos de cuadrícula comprobados; compilación, ejecución física y navegador pendientes.

## 0.3.12 web / 0.3.7 agente — iconos originales
- Extrae iconos de PackageManager a 96 px PNG, prioriza aplicaciones de TV, lotes de ocho en un ejecutor separado y revisión por actualización del paquete.
- Tabla D1 independiente de imágenes personalizadas; API autenticada por dispositivo y lectura por administrador en lotes.
- Iconos originales en inventario, editor y previsualización, con preferencia de personalización en launcher y caché del navegador.
- Migración cloudflare/migrations/003_app_icons.sql obligatoria antes de publicar Worker. Mantener vinculación y datos existentes.
- Sintaxis JS y validación de PNG comprobadas; compilación Android, migración y prueba física pendientes.

## 0.3.11 — carga de iconos propios (solo web)
- Carga visible e independiente de la galería, selector de archivo y arrastrar/soltar.
- Decodificación con respaldo de Image.decode para formatos compatibles, PNG final de hasta 256 px y límite de entrada de 20 MB.
- Vista previa del icono recién subido sin conservar la selección anterior de la galería; conserva transparencia.
- Bloqueo de cargas concurrentes y guardado durante conversión, validación de televisor y errores visibles.
- Se mantienen los cambios de 0.3.10. Sintaxis JS comprobada; carga real y renderizado pendientes de navegador.

## 0.3.10 — pestañas y filtros compactos (solo web)
- Aplicaciones y Servicios Sony en pestañas separadas; incluye paquetes asociados al firmware BRAVIA identificados en el inventario.
- Buscador compacto y filtros independientes por estado, tipo e inicio, con interruptores deslizantes y preferencias por pestaña.
- Aplicaciones internas de Android ocultas por defecto, accesibles con su filtro; grupos funcionales y descripciones Sony ampliadas.
- Lista de paquetes autorizados explícita y protecciones existentes conservadas. Los cambios de habilitación siguen requiriendo ADB local.
- Sintaxis JavaScript y pruebas de clasificación, filtros y protección superadas; comprobación visual pendiente. Sin cambios en el agente.

## 0.3.9 — búsqueda multirrepositorio (solo web)
- Dashboard Icons y selfh.st Icons como catálogos independientes, con índices públicos y CDN jsDelivr.
- Doce colecciones multicolor adicionales de Iconify, filtros por fuente, resultados intercalados y etiqueta del origen.
- Caché temporal de índices, búsqueda local de logotipos por nombre, alias y categoría, fuentes independientes ante fallos.
- PNG externos y SVG de Iconify conservan la selección y preparación existente. No requiere actualizar agente.
- Sintaxis JS, parsing de índices reales, ranking, URL fija y mezcla de resultados comprobados. Validación en navegador/CDN pendiente.

## 0.3.8 — iconos a color (solo web)
- Galería y búsqueda a color por defecto; colecciones multicolor y logotipos originales sin forzar blanco.
- Modos a color, monocromáticos y todos. Selector de color para monocromáticos; mismo color en vista previa y PNG aplicado.
- Fondos claros en miniaturas para mejorar contraste. Se conserva el agente 0.3.6.
- Sintaxis JS y pruebas de preservación de color, filtrado y URL superadas; comprobación visual/API externa pendiente.

## 0.3.7 — galería de iconos (solo web)
- Buscador amplio y galería precargada con sugerencias por aplicación y resultados de Iconify.
- Búsqueda automática con espera de 400 ms, categorías, caché temporal, ampliación de resultados hasta 192 y cancelación de búsquedas anteriores.
- Vista previa y selección explícita antes de preparar el icono; conserva carga de imágenes propias y restauración.
- Conversión SVG a PNG de 256 px en el navegador; compatible con agente 0.3.6.
- Sintaxis JavaScript y pruebas unitarias de URL, términos y filtrado superadas; validación visual y API externa pendientes.

## 0.3.6 — panel unificado
- Franja horizontal de métricas, sin apartado Inicio; actualización independiente del editor.
- Aplicaciones y servicios Sony unidos, filtros, descripciones, ayuda y conmutadores de estado real.
- Gestión local por ADB de paquetes de usuario y lista de limpieza previamente validada; componentes críticos protegidos; no se ejecutan comandos desde Cloudflare.
- Inventario de receptores de arranque (BOOT_COMPLETED y LOCKED_BOOT_COMPLETED) y control ADB individual de receptores de aplicaciones de usuario no protegidas. No garantiza el comportamiento de otros mecanismos de inicio.
- Personalizar TV reúne inicio, fondo y salvapantallas; Guardar y Actualizar arriba; Iconos mantiene su apartado.
- Pruebas JavaScript de sintaxis, validación de telemetría y protección de paquetes; compilación Android y validación visual pendientes.

## 0.3.5 — cambios en tiempo real
- WebSocket autenticado por televisor, Durable Object SQLite con hibernación; configuración por HTTPS.
- Reconexión progresiva y sincronización cada 60 segundos de respaldo.
- Confirmación rápida de revisión escrita y recarga del launcher; estado visible en el panel.
- Inicio tras reemplazar APK y al volver a la actividad; instalador verifica servicio activo.
- Conserva launcher 0.3.4, datos, vinculación y servicios originales.
- Pruebas JavaScript de notificación, revocación y rechazo sin token; compilación Android pendiente.

## 0.3.4 — editor visual y recarga del launcher
- Tres zonas de aplicaciones (dock, visibles y ocultas), arrastrar y soltar, controles alternativos y vista previa.
- Visibilidad gestionada sin desinstalar ni deshabilitar paquetes; se conserva el listado oculto original.
- Recarga automática de Home por revisión, columnas web prioritarias y confirmación de revisión/columnas cargadas.
- Instalador local con copia del APK y fuentes. Compilación y pruebas físicas pendientes.
- AirReceiverLite y AirPlayMirror Lite no se modifican.

## 0.3.3 — panel web AdaptYourTV
- Tema claro crema/coral, menú con iconos, tarjetas y controles según CSS facilitado; adaptación móvil y movimiento reducido.
- API, agente Android y vinculación sin cambios funcionales.

## 0.3.2 — AdaptYourTV
- Nombre definitivo, banner corregido e icono incrustado también en la pantalla principal del agente.
- Instalador dirigido al Sony de la red local; conserva paquete y firma. Prueba física pendiente.

## 0.3.1 — CdaptYourTV
- Nuevo nombre visible, icono vectorial, banner panorámico y símbolo de notificación.
- Conserva paquete, datos y vinculación. Compilación y prueba física pendientes.

## 0.3.0 — beta integral
- Panel con sesión persistente, métricas e inventario, editor, fondos, iconos, salvapantallas del launcher y copias de configuración.
- Sin cambios privilegiados ni control ADB remoto. Parche local de launcher para recarga e iconos. Pruebas físicas pendientes.

## 0.2.1 — código corto
- Código de ocho dígitos, teclado numérico y límite global de diez intentos por minuto.
- Se conserva la caducidad de diez minutos y la vinculación existente.

## 0.2.0 — vinculación (prueba)
- Código de un uso, tokens con hash en D1 y panel autenticado.
- Heartbeat, estado online/offline y arranque automático sujeto a Android.
- Sin cambios en launcher ni privilegios ADB. Pruebas físicas pendientes.

## 0.1.0 — prueba HTTPS
- Agente Java y verificación de conectividad.
