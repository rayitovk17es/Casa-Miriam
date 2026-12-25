# Casa · panel familiar (Myriam, Oscar, Carlota, Héctor y Nena)

App Android para una tablet de pared (PEAQ MIA TAB 11, Android 15). Es un WebView a pantalla
completa que carga `app/src/main/assets/casa-tablet.html`. Todo vive en la tablet, sin servidor.

## Descargar la APK
Siempre la última (con la sesión de GitHub iniciada en el navegador):
https://github.com/rayitovk17es/Casa-Miriam/releases/latest/download/casa.apk

Todas las versiones van firmadas con la misma clave (`app/casa.keystore`), así que se instalan
encima de la anterior sin perder nada. Es una app distinta de la de casa de Edu y Lara (`es.casa.panel`):
pueden convivir en el mismo dispositivo.

## Qué tiene
- **Inicio**: hora y tiempo · próximos eventos en el centro · hoy en casa (tareas, compra, cómo vamos) · Nena.
- **Calendario**: mes en grande, se cambia de mes con las flechas o deslizando; al tocar un día se ven sus
  eventos o se añade uno (tipo con icono propio, para quién, hora, repetir cada semana/año, nota, aviso).
- **Deberes**: deberes, trabajos de clase, exámenes y "llevar al cole" por niño, con hecho/atrasado.
  Aviso la tarde anterior por Telegram con botones ✔ y recordatorio por la mañana si siguen pendientes.
- **Compra inteligente**: lista agrupada por secciones del súper, "🔎 Revisa si queda…" según el ritmo
  al que compráis cada cosa (aprende de vosotros; "Aún queda" lo retrasa) y "Compradas antes" con buscador.
- **Tareas de casa** (reparto Myriam/Oscar) y **Cómo vamos**.
- **Iconos del tiempo** dibujados para la app.
- **Del iPhone a la tablet**: lo que apuntéis en un calendario del iPhone llamado "Casa" se manda a la
  tablet al llegar a la wifi de casa con un atajo (instrucciones en la página del QR del calendario).
- **Telegram**: resumen a las 8:00 ("qué día va a hacer", eventos de hoy, tareas, compra) y aviso a las
  19:00 de los eventos de mañana.
- **1.6.1**: el QR de Telegram explica que primero hay que crear el grupo (el enlace solo mete al bot en un grupo que
  ya existe) y avisa si en BotFather el bot no puede unirse a grupos (/setjoingroups).
- **1.6**: «¿Quién eres en casa?» la primera vez que alguien escribe en el grupo (o se añade a la familia, o está de
  paso); solo los mayores aprueban Nenapuntos y conceden premios; las tareas desde Telegram cuentan bien.
- **1.5.3**: «Desvincular chat» olvida todo lo del grupo anterior (enlace de invitación, personas); si sacan al bot o
  el grupo se borra, la tablet se desvincula sola y el QR vuelve a servir para crear el grupo.
- **1.5.2**: «leche y huevos» son dos cosas; el bot dice lo que ya estaba en la lista; «queda leche» sin «?» pregunta.
- **1.5**: revisión completa. Lo apuntado desde Telegram ya no se repite en «Casa · cambios»; la charla del grupo
  (ok, gracias, jaja, emojis, felicitaciones, «llego tarde», «voy al súper», preguntas entre vosotros) no se apunta;
  el bot contesta «¿queda leche?», «¿qué hay mañana?», «¿qué hay que comprar?», «¿qué toca hoy?»; si se contesta a
  un mensaje del bot, pregunta dónde va; nombres largos de productos van a la compra sin preguntar.
- **1.4**: el bot confirma lo que apunta con «Deshacer» (y «No era para la compra»), y si una frase no parece compra
  pregunta dónde va (recuerdo, tarea, compra o nada). En la compra: «¿Ya lo tenéis?» con Sí / No / Ya no hace falta,
  ✕ en el iPhone, y 🚫 «ya no lo compramos» en las sugerencias.
- **1.2**: eventos al calendario escribiendo en Telegram con palabras normales («el sábado que viene barbacoa con
  Lara», «Carlota tiene dentista el jueves a las 5»), con botones Deshacer / Era para la compra; apartado
  «Qué le podéis decir al bot» en la información de la app.
- **1.1**: fotos de la familia mandadas al grupo de Telegram (salvapantallas Nena / fotos / las dos), modo cumpleaños
  y aviso de regalos, Recuerdos (frases graciosas y primeras veces, «un día como hoy»), menú de la semana con
  ingredientes a la compra, resumen del domingo, Nena con el consejo de ropa en Inicio, dibujos en las misiones.
- **Información de la app** (Ajustes → Ver cómo funciona la app): explicación de todo para la familia.
- **Nenapuntos** (pestaña con la moneda de Nena): misiones del día que salen solas según haya cole, sea finde o
  vacaciones (máx. 7), botón «¡Hecho!», lo sencillo se aprueba solo y lo demás por Telegram (Aprobar / Revisar,
  y a las 20:30 «Aprobar todo lo de hoy»). Logros con el reto SuperNena, tienda de premios (precios ×3 del PDF,
  con reserva al pedir), historial y panel Familia (crear, cambiar y borrar tareas y premios, ajustes). Nenacorazones sorpresa por
  Telegram, desde el iPhone o la tablet. Los deberes marcados cuentan para la misión «Hacer los deberes».
- **Salvapantallas de día a pantalla completa**: Nena vestida según el tiempo de ahora (paraguas si llueve, gorro si
  hace frío o nieva, gafas y toalla si hace sol, bufanda si está nublado) con el cielo animado detrás (lluvia, nubes,
  sol con rayos, nieve). Cambia de lado cada 10 minutos. De noche sigue Nena durmiendo.
- **Calendarios oficiales de A Coruña**: botones 🎒 Escolar y 🎉 Festivos encima del mes (también en Ajustes y en
  el iPhone). Vacaciones y días sin cole del curso 2026/27 (Xunta) y festivos laborales de 2027 (Galicia + locales de
  A Coruña). Salen en Próximos eventos, en los avisos de Telegram ("Mañana no hay cole", "Mañana vuelve el cole",
  "Mañana es festivo") y en el calendario suscrito del iPhone.
  Para los años siguientes la tablet hace sola una previsión (marcada «previsto»): festivos de España y Galicia
  consultados cada mes en Nager.Date, martes de Carnaval de A Coruña y vacaciones del cole con las reglas de la Xunta.
- **Web del iPhone** (Añadir a pantalla de inicio): lo mismo que la tablet — inicio, calendario del mes,
  deberes, tareas, compra por secciones con "Revisa si queda" y "Compradas antes", cómo vamos — y con el
  botón **+** se añaden y editan eventos (tipo, quién, hora, repetir, nota, aviso), deberes y tareas.
- **Móviles** (botón de la barra): QR de la web para el iPhone (PIN `1001`), QR para suscribir el
  calendario en el Calendario del iPhone y QR del grupo de Telegram.
- **Tiempo** del sitio donde está la tablet (ubicación por wifi/GPS; si no, A Coruña).
- **Noche** de 21:00 a 7:00: fondo con Nena durmiendo y brillo bajo.
- Copia de seguridad diaria en `Descargas/casa-nena-copia.json` (Ajustes → Copia de seguridad).

## Puesta en marcha en la tablet
1. Instalar la APK (permitir "instalar apps desconocidas" para el navegador o Archivos).
2. Abrir Casa. Para que arranque sola: Ajustes de Android → Aplicaciones → Aplicaciones predeterminadas →
   **Aplicación de inicio → Casa**. (También al pulsar el botón de inicio y elegir "Casa · Siempre".)
3. Ajustes de Android → Batería → Casa → **Sin restricciones**.
4. Activar **Ubicación** en los ajustes de Android y permitir a Casa usarla (para el tiempo).
5. En la app, Ajustes: si no viene de serie, el token del bot de Telegram.
6. Botón **Móviles**: escanear los QR.

## Compilar
GitHub Actions (`.github/workflows/compilar-apk.yml`) compila en cada cambio y publica la APK en Releases.
