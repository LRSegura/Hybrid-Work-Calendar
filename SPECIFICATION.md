# Hybrid Work Calendar — Especificación funcional y técnica

- **Estado:** MVP completado (fases 1 a 8) y publicado como versión 0.1.0 el 2026-12-14; desarrollo en curso en `0.2.0-SNAPSHOT`.
- **Tipo de aplicación:** escritorio, Java Swing.
- **Objetivo:** visualizar un calendario de trabajo híbrido a partir de un ciclo configurable de semanas presenciales y remotas.
- **Persistencia:** archivo local de propiedades; sin base de datos.
- **Java:** 25 LTS.
- **Licencia:** MIT; repositorio público.

> Los detalles visuales y nombres de clases auxiliares son propuestas revisables. Las fechas de los ejemplos son ilustrativas, no representan necesariamente el horario laboral real del usuario.

## 1. Contexto y problema

El usuario trabaja con un esquema híbrido repetitivo. Actualmente realiza una semana presencial seguida de tres semanas remotas. Después vuelve a realizar una semana presencial y el ciclo se repite indefinidamente.

Resulta difícil determinar manualmente qué semanas serán presenciales en meses futuros o cuáles lo fueron en meses anteriores. La aplicación debe resolver este problema sin depender de un servicio externo y permitir cambiar el patrón si el esquema laboral cambia (por ejemplo, dos semanas presenciales y dos remotas).

## 2. Objetivos y alcance

### 2.1. Objetivos del MVP

- Mostrar un calendario mensual grande, legible y redimensionable dentro de la ventana principal.
- Permitir configurar la cantidad de semanas remotas y presenciales de un ciclo.
- Permitir seleccionar una semana completa en el calendario como inicio del bloque presencial.
- Restaurar el último ciclo aplicado al reiniciar la aplicación (y, desde RF-10, el último tema guardado).
- Calcular la modalidad de trabajo para cualquier fecha anterior o posterior a la referencia.
- Distinguir visualmente las semanas remotas y presenciales mediante colores y una leyenda.
- Permitir navegar entre meses, regresar al mes actual y restablecer la configuración.
- Funcionar localmente y sin conexión a Internet.

### 2.2. Fuera del alcance del MVP

- Base de datos, historial de configuraciones y sincronización de preferencias.
- Usuarios, autenticación, backend, API REST, servicios en la nube o sincronización.
- Integración con Google Calendar, Outlook u otros calendarios.
- Vacaciones, feriados, permisos, ausencias, cambios excepcionales o patrones distintos según períodos históricos.
- Exportación a PDF, CSV o ICS, vista anual, notificaciones y personalización avanzada de temas.
- Instaladores nativos y publicación de paquetes para cada sistema operativo. (Posteriormente, el usuario solicitó el paquete Debian para Linux, ver 11.13, y la publicación automatizada de versiones en GitHub Releases, ver 11.14. Los instaladores de Windows y macOS siguen fuera del alcance.)

Estas funcionalidades podrían estudiarse posteriormente, pero no deben implementarse como parte del MVP sin una solicitud explícita.

## 3. Modelo conceptual y terminología

| Concepto | Definición |
| --- | --- |
| Semana del calendario | Fila de domingo a sábado; los días laborables son de lunes a viernes. |
| Semana presencial (`ON_SITE`) | Semana perteneciente a un bloque presencial. |
| Semana remota (`REMOTE`) | Semana perteneciente a un bloque remoto. |
| Bloque presencial | Una o más semanas presenciales consecutivas. |
| Bloque remoto | Una o más semanas remotas consecutivas. |
| Ciclo | Un bloque presencial seguido de un bloque remoto. |
| Referencia (`referenceWeekStart`) | Domingo de la primera semana del bloque presencial. Es un identificador de semana, no una jornada laboral. |
| Semana seleccionada | Fila elegida como referencia pendiente; no altera el ciclo activo por sí sola. |
| Mes visible | Mes y año actualmente representados. |
| Configuración activa | Últimos parámetros válidos aplicados mediante `Generate` o recuperados del archivo. |

La notación **3×1** usa el orden remoto × presencial. Cronológicamente, el ciclo comienza con el bloque presencial y continúa con el remoto. Para 2×2, la fila elegida identifica la primera de las dos semanas presenciales; la segunda se calcula automáticamente.

## 4. Requisitos funcionales

### RF-01. Estado inicial

- Mostrar el mes actual, obtenido del reloj local del sistema.
- Leer la configuración persistente según RF-08. Si contiene un ciclo válido, restaurar ambos spinners, la referencia seleccionada y el ciclo activo; colorear inmediatamente el calendario sin exigir `Generate`.
- Si no hay ciclo guardado, usar 3 semanas remotas y 1 presencial, sin selección ni colores laborales.
- Resaltar el día actual si está visible. Nunca utilizar fechas ilustrativas como valores reales predeterminados.

### RF-02. Configuración del ciclo

| Campo | Control | Valor sin configuración | Regla |
| --- | --- | --- | --- |
| `Remote weeks` | `JSpinner` | 3 | Entero entre 1 y 52. |
| `On-site weeks` | `JSpinner` | 1 | Entero entre 1 y 52. |
| `Selected week` | Selección de fila en el calendario y etiqueta de rango no editable | Ninguna | Domingo de la primera semana presencial. |

Eliminar el campo de texto de fecha y cualquier DatePicker para elegir la referencia. No permitir seleccionar días individuales. El rango elegido se muestra en inglés (por ejemplo, `Dec 13 – Dec 19, 2026`). Se pueden seleccionar semanas pasadas o futuras y semanas que atraviesan dos meses o años.

### RF-03. Generar calendario

Al pulsar **Generate**:

1. Confirmar los valores pendientes de los spinners y validar los parámetros y la semana seleccionada.
2. Construir una configuración candidata inmutable, con el domingo seleccionado como referencia.
3. Guardar la configuración de forma segura según RF-08 y, si tiene éxito, convertirla en el nuevo ciclo activo.
4. Redibujar el mes visible y actualizar la información de la configuración activa. Mantener la selección y el mes visible.

Si no hay selección, deshabilitar `Generate` o mostrar una validación clara en inglés. Si hay parámetros inválidos o falla la escritura, mostrar un error en inglés; conservar el ciclo activo y el último archivo válido. Seleccionar otra fila o editar los spinners no cambia los colores laborales ni el archivo hasta generar correctamente. Aplicar de nuevo reemplaza el ciclo anterior para todas las fechas.

### RF-04. Calendario mensual

- Siete columnas de domingo a sábado, con encabezados `Sun`, `Mon`, `Tue`, `Wed`, `Thu`, `Fri`, `Sat`.
- Cuadrícula estable de seis filas y siete columnas (42 fechas consecutivas), redimensionable, construida con Swing.
- Cada celda muestra el número del día. Los días de meses adyacentes aparecen atenuados, pero pertenecen a su fila real.
- Cada fila representa una única semana, identificada por su domingo real. Mantener la misma clasificación al cambiar de mes o año.
- Sábado y domingo aparecen desactivados visualmente: fondo neutro, texto atenuado y sin colores remoto/presencial. No representan días laborables ni tienen selección individual.
- Los fines de semana siguen siendo parte de la superficie de interacción de la fila; pasar el cursor o hacer clic sobre ellos debe resaltar o seleccionar la semana completa, no el día. No usar `setEnabled(false)` en un componente receptor si impide esta interacción.
- Mostrar correctamente meses de 28, 29, 30 y 31 días y cambios de año.

### RF-05. Identificación visual

- `Remote`: verde suave (propuesta `#DAEDE0`). `On-site`: naranja suave (propuesta `#FFE0B2`). Solo lunes a viernes.
- Sin ciclo activo: fondo neutro. `Non-working days`: fondo gris neutro (propuesta `#E9E9E9`).
- Día actual: borde o indicador independiente de la modalidad, también en fines de semana.
- Leyenda permanente en inglés; tooltip o descripción textual de modalidad para no depender solo del color. Los fines de semana se describen como `Non-working day`.
- Hover: al entrar en cualquier celda o componente hijo de una fila, resaltar suavemente las siete celdas como unidad. Al mover el cursor dentro de la misma fila no debe parpadear. Al salir, restaurar la apariencia previa.
- Selección: al hacer clic en cualquier parte de una fila, sustituir la selección anterior por esa semana y mantenerla resaltada aunque el cursor salga. Usar un borde continuo o un tinte azul tenue diferente del hover (propuestas: hover `#E5EDF6`, selección `#A9C4E8`). No reemplazar permanentemente los colores de modalidad ni convertir los fines de semana en laborables. Preferir bordes o superposiciones suaves y conservar contraste.
- Selección y hover son estados independientes: el hover nunca borra la selección. Solo una semana puede estar seleccionada; no se requiere seleccionar ambas filas para 2×2.
- Proporcionar selección por teclado (por ejemplo, flechas entre filas y Enter/Espacio para seleccionar), con indicador de foco. Mantener fechas, modo, día actual, selección y hover distinguibles.
- Los colores propuestos corresponden al tema claro. El tema oscuro (RF-09) conserva el mismo significado con versiones oscuras y apagadas: verde para `Remote`, naranja o ámbar para `On-site`, gris para `Non-working days`, contorno azul claro para la selección y rojo claro para el día actual.

### RF-06. Navegación

| Control | Comportamiento |
| --- | --- |
| `Previous month` / `Next month` | Retroceder o avanzar un mes. |
| `Today` | Regresar al mes actual. |
| Indicador del mes | Nombre inglés, por ejemplo `January 2027`. |

Navegar no modifica los spinners, la selección pendiente, el ciclo activo ni el archivo. Identificar la selección por `LocalDate`, no por índice de fila; restaurar su resaltado si vuelve a estar visible. Si la semana no es visible, mantener su rango en la etiqueta `Selected week`. Limpiar el hover al reconstruir la vista.

### RF-07. Restablecer configuración

Al pulsar **Reset**:

- Guardar el estado sin ciclo activo (3×1, sin referencia) en el archivo de configuración.
- Si la escritura es exitosa, eliminar ciclo activo y selección pendiente, restaurar spinners, limpiar hover y mensajes, regresar al mes actual y eliminar los colores laborales. Mantener fines de semana desactivados y el indicador de hoy.
- Si falla la escritura, informar en inglés y conservar el estado anterior; no afirmar que se ha restablecido la configuración persistente.

No se requiere confirmación. Reiniciar la aplicación después de un reset exitoso no debe recuperar el ciclo eliminado.

### RF-08. Persistencia local

**Diseño propuesto:** archivo de texto de propiedades Java en `~/.hybrid-work-calendar/config.properties` (Linux), resuelto de manera portable mediante `Path.of(System.getProperty("user.home"), ".hybrid-work-calendar", "config.properties")`. No codificar `/home/username`, no escribir en el directorio del repositorio, no utilizar base de datos ni librerías externas. Utilizar `java.util.Properties` y `java.nio.file`.

Ejemplo de archivo con ciclo activo (la propiedad `theme` se describe en RF-10):

```properties
schemaVersion=1
remoteWeeks=3
onSiteWeeks=1
referenceWeekStart=2026-12-13
theme=DARK
```

La fecha se almacena en ISO-8601 (`LocalDate.toString()`), siempre un domingo. El archivo inicial contiene `schemaVersion=1`, `remoteWeeks=3`, `onSiteWeeks=1`, `referenceWeekStart=` y `theme=LIGHT`; el reseteado, los mismos valores del ciclo y el tema que ya estuviera guardado. Una referencia vacía significa que no hay ciclo activo; no aplicar colores automáticamente en ese caso.

- En el primer arranque, crear el directorio y el archivo con los valores iniciales si no existen. Si no es posible, informar en inglés y permitir abrir la vista neutra; la aplicación podrá reintentar al generar o resetear.
- Leer y validar la versión de esquema, cantidades y referencia al iniciar. Ante archivo ilegible, corrupto, valores inválidos o versión desconocida, mostrar un aviso en inglés y abrir el estado inicial sin sobrescribir silenciosamente el archivo. Un `Generate` o `Reset` explícito podrá reemplazarlo.
- Guardar inmediatamente después de validar `Generate` y al ejecutar `Reset`, antes de confirmar el nuevo estado en memoria, y después de aplicar un cambio de tema (RF-10). No guardar ediciones pendientes, hover ni navegación. No depender del cierre normal de la ventana.
- Escribir en un temporal en el mismo directorio y reemplazar el archivo mediante `Files.move` con `ATOMIC_MOVE` y `REPLACE_EXISTING` cuando el sistema lo soporte; contemplar alternativa con `REPLACE_EXISTING` y limpiar temporales. No truncar directamente el archivo válido. Reportar los errores de escritura.
- Cargar el último ciclo y el tema al abrir y mostrar el mes actual; no persistir el mes visitado, tamaño o posición de ventana ni otras preferencias todavía.
- Aislar las operaciones de archivo en `ApplicationConfigStore`, único responsable de escribir el archivo, con una ruta inyectable para pruebas. Cada guardado lee el archivo actual y modifica solo sus propias entradas, de modo que ninguna operación sobrescribe otra con una copia desactualizada. No efectuar E/S de archivos dentro del dominio ni del código de pintura del calendario. Realizar E/S fuera del EDT y coordinar el resultado en el EDT; evitar operaciones simultáneas de guardado/reset.
- No almacenar datos personales ni sincronizar la configuración con terceros. Documentar ruta, formato y comportamiento de recuperación en el README.

### RF-09. Temas de la aplicación

Requisito incorporado después del MVP, por solicitud expresa del usuario.

- Ofrecer dos temas: `Light` (FlatLaf Light) y `Dark` (FlatLaf Dark). Ambos comparten distribución, tipografía, interacción y significado de los colores; el tema claro conserva el aspecto existente.
- Elegirlos en una barra de menú estándar (`JMenuBar`) con el menú `View` y el submenú `Appearance`, cuyas opciones `Light` y `Dark` son `JRadioButtonMenuItem` mutuamente excluyentes de un `ButtonGroup`. La opción marcada coincide siempre con el look and feel instalado. Accesible con teclado (`Alt+V`, `A`, `L`/`D`). No añadir menús vacíos ni un conmutador de tema en la barra del calendario. Conservar la barra de título nativa del sistema operativo.
- El cambio de tema es inmediato y en el EDT, sin reiniciar ni recrear la ventana, el estado ni la configuración del ciclo. Elegir el tema activo y ya guardado no hace nada.
- Un cambio de tema conserva el mes visible, el ciclo activo, la semana seleccionada y la enfocada, los valores pendientes de los spinners (incluido el texto aún no confirmado o inválido), el mensaje de estado y su gravedad, el tamaño y la posición de la ventana, las operaciones de archivo en curso y el estado habilitado de `Generate` y `Reset`. Nunca aplica ni guarda ajustes pendientes ni ejecuta `Generate` o `Reset`; la única escritura que provoca es la del propio tema (RF-10).
- El tema elegido se guarda y se restaura al iniciar según RF-10. `Reset` restablece solo el ciclo, no el tema.
- Si un tema no puede instalarse o validarse, reinstalar el anterior, volver a marcar su opción, refrescar la interfaz con él, registrar el fallo y mostrar un mensaje claro en inglés, sin terminar la aplicación ni alterar el estado. Si tampoco puede restaurarse el anterior, informarlo explícitamente.

### RF-10. Persistencia de la preferencia de apariencia

Requisito incorporado después del MVP, por solicitud expresa del usuario.

- Guardar el tema en el archivo de RF-08 como propiedad opcional `theme`, con los valores estables `LIGHT` y `DARK` (independientes de las etiquetas del menú). Mantener `schemaVersion=1`: la propiedad no cambia el significado de las demás.
- Guardar inmediatamente después de un cambio de tema instalado correctamente, sin `Generate` ni cierre de la aplicación. No guardar un tema cuya instalación falló. Elegir el tema activo y ya guardado no reinstala ni escribe nada; si su guardado anterior falló, se reintenta sin reinstalarlo.
- Al iniciar, leer la configuración una sola vez, fuera del EDT y antes de crear la ventana; instalar el tema guardado antes de construir cualquier componente, sin pasar visiblemente por `Light`. Si el tema guardado no puede instalarse, usar `Light` sin modificar la preferencia; si tampoco, aplicar el error de inicialización existente.
- `Light` es el predeterminado: primer arranque, archivo sin `theme` (versiones anteriores, que siguen siendo válidas y no se reescriben solo por eso; la propiedad se añade en el siguiente guardado), valor inválido (se registra una advertencia y no se modifica el archivo; un ciclo válido se restaura igualmente) y archivo ilegible, corrupto o de esquema desconocido.
- Un ciclo inválido en un archivo de esquema reconocido no invalida un tema válido: el tema se restaura y el ciclo sigue el tratamiento de RF-08.
- `Generate` y `Reset` conservan el tema guardado (o escriben `LIGHT` si el archivo no tenía uno válido o se reemplaza por inutilizable). Guardar el tema conserva el resto del archivo tal como está, incluidos valores laborales inválidos; si el archivo no puede conservarse (ilegible, corrupto o de esquema desconocido), el guardado del tema falla sin modificarlo.
- Si el tema se instala pero no puede guardarse, se mantiene durante la sesión, se conserva el archivo anterior y se informa en inglés en el área de mensajes, indicando que puede reintentarse eligiéndolo de nuevo. El resultado de una elección anterior que ya fue sustituida no se informa como si fuera la última. Las respuestas asíncronas nunca cambian el tema activo.
- Todas las operaciones de archivo se ejecutan en un único hilo, en orden; el cierre de la ventana permite terminar las pendientes. Los cambios rápidos de tema o un cambio durante `Generate` o `Reset` no pierden información.

## 5. Reglas de negocio y algoritmo

### 5.1. Principios

1. Cada semana comienza el domingo y termina el sábado. Los cinco días de lunes a viernes son laborables.
2. La referencia es el domingo de la fila elegida, primera semana del bloque presencial.
3. El ciclo se repite sin interrupciones hacia el pasado y el futuro; su duración es la suma de ambos bloques.
4. No se modifica por feriados, cambios de mes o año ni años bisiestos.
5. No generar ni almacenar un historial de fechas. El dominio puede clasificar cualquier día por su semana, pero la interfaz no pinta modalidad laboral en fines de semana.

Cambiar de 3×1 a 2×2 reemplaza el patrón global; no se conserva un historial de configuraciones ni se reproducen cambios históricos reales.

### 5.2. Algoritmo

Usar `LocalDate`, `DayOfWeek`, `TemporalAdjusters`, `ChronoUnit.WEEKS` y `Math.floorMod`.

```java
LocalDate weekStart = date.with(
    TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)
);

long weeks = ChronoUnit.WEEKS.between(referenceWeekStart, weekStart);
long cycleLength = (long) onSiteWeeks + remoteWeeks;
long position = Math.floorMod(weeks, cycleLength);

return position < onSiteWeeks
        ? WorkMode.ON_SITE
        : WorkMode.REMOTE;
```

Validar la referencia antes de calcular. `Math.floorMod` es obligatorio para semanas anteriores a la referencia; no reemplazar por `%`. El cálculo debe ser de costo constante respecto a la distancia a la referencia. La fecha de inicio de cada fila y la clasificación del dominio deben emplear exactamente la misma convención de domingo.

### 5.3. Ejemplo: patrón 3×1

Referencia ilustrativa: domingo 13/12/2026, cuya semana laboral comienza el lunes 14/12/2026.

| Domingo de la fila | Desplazamiento | Posición | Modalidad de lunes a viernes |
| --- | ---: | ---: | --- |
| 15/11/2026 | -4 | 0 | On-site |
| 22/11/2026 | -3 | 1 | Remote |
| 29/11/2026 | -2 | 2 | Remote |
| 06/12/2026 | -1 | 3 | Remote |
| 13/12/2026 | 0 | 0 | On-site |
| 20/12/2026 | 1 | 1 | Remote |
| 27/12/2026 | 2 | 2 | Remote |
| 03/01/2027 | 3 | 3 | Remote |
| 10/01/2027 | 4 | 0 | On-site |
| 17/01/2027 | 5 | 1 | Remote |

La fila del 27/12/2026 al 02/01/2027 mantiene el mismo modo en ambos meses; domingo y sábado se muestran neutros.

### 5.4. Ejemplo: patrón 2×2

Misma referencia ilustrativa; seleccionar una sola fila inicia dos semanas presenciales consecutivas.

| Domingo de la fila | Modalidad de lunes a viernes |
| --- | --- |
| 29/11/2026 | Remote |
| 06/12/2026 | Remote |
| 13/12/2026 | On-site |
| 20/12/2026 | On-site |
| 27/12/2026 | Remote |
| 03/01/2027 | Remote |
| 10/01/2027 | On-site |
| 17/01/2027 | On-site |

## 6. Diseño de la interfaz

### 6.1. Boceto de distribución

```text
+-----------------------------------------------------------------------+
| Hybrid Work Calendar                                                  |
| Remote weeks [ 3 ]   On-site weeks [ 1 ]     [Generate] [Reset]       |
| Selected week: Jan 10 – Jan 16, 2027                                  |
+-----------------------------------------------------------------------+
| [<]                       January 2027                    [>] [Today] |
+---------+---------+---------+---------+---------+---------+-----------+
|   Sun   |   Mon   |   Tue   |   Wed   |   Thu   |   Fri   |    Sat    |
+---------+---------+---------+---------+---------+---------+-----------+
|  (27)   |   28    |   29    |   30    |   31    |    1    |    (2)    |
|   (3)   |    4    |    5    |    6    |    7    |    8    |    (9)    |
|  (10)   |   11    |   12    |   13    |   14    |   15    |   (16)    | <- selected row
|  (17)   |   18    |   19    |   20    |   21    |   22    |   (23)    |
|  (24)   |   25    |   26    |   27    |   28    |   29    |   (30)    |
|  (31)   |    1    |    2    |    3    |    4    |    5    |    (6)    |
+---------+---------+---------+---------+---------+---------+-----------+
| Remote [green]  On-site [orange]  Non-working days [gray]             |
| Active cycle: 3 remote weeks + 1 on-site week                         |
+-----------------------------------------------------------------------+
```

Los paréntesis indican días no laborables en este boceto, no un formato obligatorio. La fila seleccionada tiene un resaltado persistente; otra fila puede tener hover. La cuadrícula se expande en ambas dimensiones.

### 6.2. Componentes y layouts

| Elemento | Componente o estrategia |
| --- | --- |
| Ventana principal | `JFrame` con `BorderLayout`. |
| Zona de configuración | `JPanel` con `FlowLayout`, `GridBagLayout` u otro layout estándar adecuado. |
| Navegación | `JPanel`, `JButton`, `JLabel`. |
| Encabezados de días | Panel independiente con `GridLayout(1, 7)`. |
| Cuadrícula de fechas | `JPanel` con `GridLayout(6, 7, 4, 4)`. |
| Celda individual | `JPanel` con `JLabel`, borde y fondo según modalidad. |
| Leyenda y estado | `JPanel` con etiquetas y muestras de color. |
| Validaciones | Etiqueta de estado o `JOptionPane` asociado a la ventana. |

Usar layout managers en lugar de posicionamiento absoluto. Como propuesta, iniciar con un tamaño preferido cercano a 1000×720 píxeles y un mínimo que evite ocultar los controles; los tamaños exactos pueden ajustarse durante las pruebas visuales. La implementación usa 1000×760 como tamaño inicial y 720×560 como mínimo, escalados con FlatLaf y limitados a la pantalla; desde RF-09, el mínimo suma la altura de la barra de menú (720×585 al 100 %) para que el calendario conserve el espacio de sus seis semanas.

### 6.3. Generación de fechas del calendario

Mantener el mes visible mediante `YearMonth`. Para cada renderizado:

```java
LocalDate firstOfMonth = visibleMonth.atDay(1);
LocalDate firstVisibleDay = firstOfMonth.with(
    TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)
);

for (int index = 0; index < 42; index++) {
    LocalDate date = firstVisibleDay.plusDays(index);
    // Crear o actualizar la celda de esta fecha.
}
```

La celda debe determinar si pertenece al mes visible comparando `YearMonth.from(date)` con `visibleMonth`. Identificar cada fila por su domingo (`firstVisibleDay.plusWeeks(index / 7)`). Para los días laborables, si hay ciclo activo, consultar `WorkSchedule`; para fines de semana aplicar el estilo neutro. Mantener los listeners de fila activos también en las etiquetas hijas. Al reconstruir componentes, llamar a `revalidate()` y `repaint()` cuando corresponda.

## 7. Arquitectura técnica

### 7.1. Tecnologías y decisiones iniciales

- Java 25 LTS como versión objetivo y requisito de ejecución.
- Java Swing y AWT (`java.desktop`) para la interfaz.
- API `java.time` para fechas y cálculos calendáricos.
- Maven con estructura estándar, packaging JAR y `maven.compiler.release=25`.
- Repositorio público con licencia MIT; conservar `LICENSE` e incluir sus metadatos en el POM.
- JUnit Jupiter como dependencia opcional exclusiva de pruebas; se recomienda para ejecutar las pruebas mediante Maven.
- FlatLaf (`com.formdev:flatlaf`, Apache 2.0) como única dependencia de ejecución, con los temas FlatLaf Light y FlatLaf Dark (RF-09), por decisión expresa del usuario posterior al MVP. Se incluye en un JAR ejecutable autocontenido mediante Maven Shade. No incorporar otras dependencias de ejecución externas.
- Sin Spring, Quarkus, ORM, inyección de dependencias externa ni arquitectura distribuida.
- Una aplicación monolítica de escritorio, pequeña y modular por paquetes.

Revisar primero el POM y la estructura del repositorio existente.

### 7.2. Organización propuesta

```text
hybrid-work-calendar/
├── AGENTS.md
├── SPECIFICATION.md
├── README.md
├── CHANGELOG.md
├── LICENSE
├── pom.xml
├── .gitignore
├── .github/
│   ├── dependabot.yml
│   └── workflows/
│       ├── ci.yml
│       └── release.yml
├── packaging/
│   ├── linux/
│   │   ├── build-app-image.sh
│   │   ├── build-deb.sh
│   │   ├── common.sh
│   │   └── hybrid-work-calendar.desktop.template
│   └── release/
│       ├── build-release-assets.sh
│       ├── verify-release-assets.sh
│       ├── validate-release-version.sh
│       ├── project-version.sh
│       ├── release-notes.sh
│       └── test-release-notes.sh
└── src/
    ├── main/
    │   ├── resources/
    │   │   ├── META-INF/NOTICE
    │   │   └── com/github/lrsegura/hybridworkcalendar/ui/
    │   │       ├── icons/
    │   │       │   ├── app-icon.svg
    │   │       │   ├── app-icon-16.svg
    │   │       │   └── app-icon-{16,32,48,64,128,256,512}.png
    │   │       └── theme/
    │   │           ├── FlatLaf.properties
    │   │           ├── FlatLightLaf.properties
    │   │           └── FlatDarkLaf.properties
    │   └── java/
    │       └── com/github/lrsegura/hybridworkcalendar/
    │           ├── Main.java
    │           ├── domain/
    │           │   ├── WorkMode.java
    │           │   ├── WorkSchedule.java
    │           │   └── CalendarMonth.java
    │           ├── config/
    │           │   ├── ApplicationConfigStore.java
    │           │   ├── ConfigLoadResult.java
    │           │   └── ThemePreference.java
    │           └── ui/
    │               ├── Appearance.java
    │               ├── ApplicationTheme.java
    │               ├── ApplicationIcons.java
    │               ├── MainFrame.java
    │               ├── MainMenuBar.java
    │               ├── MainPanel.java
    │               ├── CalendarPanel.java
    │               ├── DayCell.java
    │               ├── CalendarStyle.java
    │               ├── ChevronIcon.java
    │               ├── IndicatorIcon.java
    │               ├── WeekRangeFormat.java
    │               ├── SwatchIcon.java
    │               └── WrapLayout.java
    └── test/
        └── java/
            └── com/github/lrsegura/hybridworkcalendar/
                ├── domain/
                │   ├── WorkScheduleTest.java
                │   └── CalendarMonthTest.java
                ├── config/
                │   └── ApplicationConfigStoreTest.java
                └── ui/
                    ├── AppearancePreferenceTest.java
                    ├── AppearanceTest.java
                    ├── ApplicationIconsTest.java
                    ├── CalendarPanelTest.java
                    ├── CalendarPanelInteractionTest.java
                    ├── FlatLafExtension.java
                    ├── MainPanelTest.java
                    ├── ManualExecutor.java
                    ├── MainPanelLayoutTest.java
                    ├── MainMenuBarTest.java
                    ├── MainPanelPersistenceTest.java
                    ├── SwingTestSupport.java
                    ├── ThemeContrastTest.java
                    ├── ThemeSwitchTest.java
                    ├── WeekRangeFormatTest.java
                    └── WrapLayoutTest.java
```

Las clases de `ui` distintas de `Appearance`, `MainFrame`, `MainPanel` y `CalendarPanel` son auxiliares de presentación y se declaran con visibilidad de paquete.

`Appearance` registra los recursos de `ui/theme` como fuente de valores por defecto de FlatLaf e instala el tema claro en el EDT antes de crear la ventana; es la única clase que instala un look and feel. `FlatLaf.properties` contiene radios, tamaños, tipografía y clases de estilo comunes a cualquier tema; `FlatLightLaf.properties` y `FlatDarkLaf.properties` definen las mismas claves `HybridWorkCalendar.*` con los colores de cada tema. `ApplicationTheme` enumera los temas. `CalendarStyle` solo conserva las claves, lee los valores mediante `UIManager` cuando se necesitan y no guarda colores en campos estáticos. Estos recursos son independientes del archivo de configuración del usuario.

Cambio de tema en ejecución: `Appearance.changeTheme` ignora el tema activo; instala y valida el solicitado; actualiza los delegados de todas las ventanas con `FlatLaf.updateUI()`; y ejecuta un refresco de presentación de la aplicación (`MainPanel.refreshTheme()`, que refresca celdas, nombres de días, leyenda, iconos, indicador del ciclo, mensaje de estado según su gravedad y tamaños medidos con las fuentes). El refresco no llama a `showMonth()`, no ejecuta acciones, no lee ni escribe archivos y no cambia el tamaño de la ventana. Si la instalación falla, reinstala el tema anterior y refresca con él. Los colores y márgenes que fija la aplicación no son `UIResource`, porque Swing reemplaza esos valores al actualizar los delegados.

Icono de la aplicación: `app-icon.svg` es la fuente vectorial principal (rejilla de 256 unidades) y `app-icon-16.svg` su versión simplificada para 16 × 16 píxeles. Los PNG de 16 a 512 píxeles se generan a partir de ellos con librsvg (`rsvg-convert`) y se incluyen en el repositorio y en el JAR; en ejecución no se renderiza SVG ni se escalan imágenes. `ApplicationIcons` los carga del classpath con `ImageIO` y `MainFrame` los entrega a `Window#setIconImages` antes de mostrarse, para que el sistema operativo elija el tamaño. Un archivo ausente o ilegible se registra como advertencia y se omite; sin ninguno, se mantiene el icono predeterminado de la plataforma. El icono es el mismo en ambos temas y el cambio de tema no lo modifica ni lo recarga.

`com.github.lrsegura.hybridworkcalendar` es el namespace propuesto en el comando Maven; preservar el namespace real del repositorio si difiere. No usar paquetes por defecto en una implementación nueva.

### 7.3. Responsabilidades de las clases

| Clase | Responsabilidad |
| --- | --- |
| `Main` | Punto de entrada; leer la configuración fuera del EDT y, en el EDT, instalar el tema guardado y crear la ventana. |
| `WorkMode` | Enum con `REMOTE` y `ON_SITE`. |
| `WorkSchedule` | Modelo inmutable de la configuración activa, validación de invariantes y cálculo de modalidad por fecha. No depende de Swing. |
| `CalendarMonth` | Fechas del mes visible: 42 fechas consecutivas, filas identificadas por su domingo, días del mes y adyacentes. No depende de Swing ni conoce modalidades. |
| `Appearance` | Instalación del tema guardado al iniciar (con `Light` como alternativa) y cambio de tema en ejecución con validación y recuperación; registra los recursos de `ui/theme`. No lee ni escribe archivos. |
| `ApplicationTheme` | Enum con `LIGHT` y `DARK`, su nombre visible, su look and feel FlatLaf y su `ThemePreference`. |
| `ApplicationIcons` | Carga del icono de la aplicación desde los PNG de `ui/icons` en todos sus tamaños, omitiendo con una advertencia los ausentes o ilegibles. No genera ni transforma imágenes. |
| `MainFrame` | Ventana principal (título, icono, tamaño, cierre y barra de menú); contiene `MainPanel` y conecta el menú con `Appearance` y con el guardado del tema. |
| `MainMenuBar` | Barra de menú `View → Appearance → Light/Dark`, sincronizada con el tema instalado. |
| `MainPanel` | Contenido de la ventana: controles, validación de entrada, coordinación de los estados pendiente, activo y persistido (ciclo y tema), y navegación. Se separa de `MainFrame` para probar esta coordinación sin entorno gráfico. |
| `CalendarPanel` | Representar 42 celdas, gestionar hover y selección por fila, y notificar la referencia elegida sin duplicar el algoritmo laboral. |
| `ApplicationConfigStore` | Leer, validar y guardar el ciclo y el tema mediante un archivo de propiedades; único responsable de escribirlo; ruta inyectable. No depende de Swing. |
| `ConfigLoadResult` | Resultado inmutable de la carga: archivo creado, sin ciclo, ciclo restaurado, archivo inválido o inaccesible, con el aviso correspondiente, y el tema guardado con su posible advertencia. |
| `ThemePreference` | Enum `LIGHT`/`DARK` del tema guardado, sin dependencias de Swing ni FlatLaf. |

Se puede extraer una clase auxiliar para las fechas del mes o una celda personalizada si mejora la claridad y la capacidad de prueba. No introducir capas, interfaces ni patrones adicionales sin una necesidad concreta.

Contrato de dominio propuesto:

```java
public enum WorkMode {
    REMOTE,
    ON_SITE
}
```

```java
public final class WorkSchedule {
    public WorkSchedule(LocalDate referenceWeekStart,
                        int remoteWeeks,
                        int onSiteWeeks) {
        // Validar invariantes y almacenar parámetros inmutables.
    }

    public WorkMode getWorkMode(LocalDate date) {
        // Calcular la posición de la semana dentro del ciclo.
    }
}
```

`WorkSchedule` debe rechazar referencias nulas, fechas de referencia que no sean domingos y cantidades fuera del intervalo válido. Las fechas de consulta no pueden ser nulas. Utilizar excepciones estándar apropiadas y mensajes claros. La interfaz debe manejar los errores esperados de entrada sin mostrar un stack trace al usuario.

### 7.4. Estado y flujo de datos

```text
CalendarPanel -- selección de fila --> MainPanel (estado pendiente)
MainPanel -- Generate / Reset / tema --> ApplicationConfigStore (archivo local)
MainPanel -- ciclo aplicado --> WorkSchedule (inmutable)
MainPanel -- mes, selección y ciclo --> CalendarPanel (42 fechas de CalendarMonth)
CalendarPanel -- clasificación --> WorkSchedule
Main -- carga única al iniciar --> ApplicationConfigStore
Main -- tema guardado --> Appearance (antes de crear la ventana)
Main -- configuración cargada --> MainFrame / MainPanel
```

- Separar estado pendiente (spinners, `selectedWeekStart`), activo (`WorkSchedule`), de presentación (`visibleMonth`, `hoveredWeekStart`) y persistido (último ciclo válido).
- El ciclo activo puede estar ausente; no agregar un tercer modo al enum solo para representar ausencia de configuración ni fin de semana.
- El renderizado no modifica el ciclo ni escribe archivos. No usar variables globales mutables ni singletons.
- Tras cargar la configuración, restaurar selección y spinners desde el ciclo activo. Mantener el mes actual como vista inicial.

### 7.5. Event Dispatch Thread (EDT)

Crear y mostrar la interfaz con `SwingUtilities.invokeLater` o `EventQueue.invokeLater`.

```java
public static void main(String[] args) {
    SwingUtilities.invokeLater(() -> {
        MainFrame frame = new MainFrame();
        frame.setVisible(true);
    });
}
```

Todas las mutaciones de componentes Swing deben ocurrir en el EDT. El cálculo de 42 fechas es ligero y puede realizarse directamente en los manejadores de eventos. El cálculo no necesita `SwingWorker`; la lectura y escritura del archivo deben ejecutarse fuera del EDT, por ejemplo con `SwingWorker`, actualizando la interfaz en el EDT y evitando guardados concurrentes.

## 8. Requisitos no funcionales

| ID | Requisito |
| --- | --- |
| RNF-01 | Ejecutarse en un escritorio Linux con JDK compatible. Utilizar APIs portables para facilitar ejecución en Windows y macOS; estos últimos no se consideran verificados sin pruebas. |
| RNF-02 | Funcionar sin Internet una vez compilada y con los requisitos de ejecución disponibles. |
| RNF-03 | Navegar y redibujar el calendario sin bloqueos perceptibles en condiciones normales. |
| RNF-04 | Utilizar memoria acotada: representar solo el mes visible (42 fechas), no todos los años posibles. |
| RNF-05 | Separar lógica de dominio e interfaz gráfica para permitir pruebas sin entorno gráfico. |
| RNF-06 | Usar nombres de clases, métodos, variables y paquetes en inglés; todos los textos visibles al usuario en inglés (incluidos nombres de meses y días, tooltips, mensajes y diálogos; usar `Locale.ENGLISH` cuando corresponda). |
| RNF-07 | Mantener fechas como `LocalDate` o `YearMonth`, no como cadenas ni marcas de tiempo para el cálculo del ciclo. |
| RNF-08 | Persistir exclusivamente el ciclo válido y el tema (RF-10) en el archivo local definido en RF-08; no enviar datos fuera de la aplicación. |
| RNF-09 | Mantener contraste legible, navegación mediante teclado y controles Swing estándar siempre que sea posible. En ambos temas, el texto mantiene al menos 4.5:1 sobre sus fondos reales (incluidas las superposiciones translúcidas de hover y selección), y los contornos e indicadores esenciales, así como el texto atenuado de los días de meses adyacentes, al menos 3:1. |
| RNF-10 | Proporcionar instrucciones reproducibles de compilación, pruebas y ejecución en `README.md`. |

## 9. Estrategia de pruebas

### 9.1. Pruebas automatizadas de dominio

Usar fechas fijas. Referencia: domingo 13/12/2026 salvo indicación contraria.

| ID | Escenario | Resultado esperado |
| --- | --- | --- |
| T01 | 3×1, referencia y lunes 14/12/2026 | ON_SITE. |
| T02 | 3×1, lunes 21/12, 28/12/2026 y 04/01/2027 | REMOTE. |
| T03 | 3×1, 11/01/2027 | ON_SITE. |
| T04 | 3×1, 07/12 y sábado 12/12/2026 | REMOTE. |
| T05 | 3×1, 16/11/2026 | ON_SITE. |
| T06 | 3×1, sábado 19/12 y domingo 20/12/2026 | ON_SITE y REMOTE, respectivamente, en el dominio; ambos neutros en UI. |
| T07 | 2×2, 14 y 21/12/2026 | ON_SITE. |
| T08 | 2×2, 28/12/2026 y 04/01/2027 | REMOTE. |
| T09 | 2×2, 30/11 y 07/12/2026 | REMOTE. |
| T10 | 3×1, 31/12/2026 y 01/01/2027 | REMOTE. |
| T11 | Cantidades 0, negativas o mayores de 52 | Rechazo. |
| T12 | Referencia lunes 14/12/2026 o nula | Rechazo. |
| T13 | Fecha de consulta nula | Rechazo explícito. |
| T14 | Patrones 1×1 y 52×52 | Límites correctos. |
| T15 | Fecha desplazada un ciclo completo en ambas direcciones | Misma modalidad. |
| T16 | Fechas alejadas varios años | Cálculo directo correcto. |

### 9.2. Pruebas de calendario y selección

| ID | Escenario | Resultado esperado |
| --- | --- | --- |
| T17 | Febrero 2024 y 2027 | 29 y 28 días; 42 celdas en ambos. |
| T18 | Agosto 2026 (empieza sábado) | Seis filas, sin omitir fechas. |
| T19 | Noviembre 2026 (empieza domingo) | Primera celda 01/11/2026. |
| T20 | Navegar diciembre ↔ enero | Mes y año correctos. |
| T21 | Clic en lunes, sábado o domingo de una misma fila | Misma referencia dominical, sin selección individual. |
| T22 | Hover entre hijos de una fila, salida, clic en otra fila | Hover sin parpadeo, selección única persistente. |
| T23 | Selección de fila que cruza mes/año y navegación | Identidad estable; resaltado al volver, rango visible incluso fuera de mes. |
| T24 | Editar spinners o seleccionar otra fila sin Generate | Ciclo activo y archivo intactos. |
| T25 | Generar 2×2 seleccionando una fila | Dos semanas presenciales, luego dos remotas. |

### 9.3. Pruebas de persistencia

Usar directorios temporales (JUnit `@TempDir`), nunca el home real.

| ID | Escenario | Resultado esperado |
| --- | --- | --- |
| T26 | Primer arranque sin archivo ni directorio | Creación del archivo inicial, sin ciclo activo. |
| T27 | Guardar ciclo 3×1 o 2×2 y cargar una nueva instancia | Mismos parámetros y domingo de referencia; misma clasificación. |
| T28 | Archivo malformado, versión desconocida, referencia no domingo o cantidades inválidas | Aviso, estado inicial, archivo original intacto. |
| T29 | Reset y reinicio | 3×1 sin referencia ni ciclo. |
| T30 | Error de escritura al generar/resetear | Error visible, ciclo previo conservado; sin éxito ficticio. |
| T31 | Selección y navegación sin aplicar | No modificar archivo. |

### 9.4. Verificación manual de interfaz

- Primer inicio, restauración del ciclo guardado, mes actual y textos íntegramente en inglés.
- Hover de fila desde cualquier día, incluso fin de semana y componentes hijos; selección mantenida tras mover el cursor; diferenciar hover de selección.
- Verificar sábado/domingo neutros, incluso seleccionados; comprobar leyenda, indicador de hoy, contraste y navegación de teclado.
- Generar 3×1 y 2×2, comparar ejemplos, navegar ambos sentidos y verificar semanas compartidas.
- Probar spinners inválidos, generación sin selección y errores de archivo; verificar que no cambian el ciclo previo.
- Redimensionar/maximizar; probar `Today`, `Reset` y reinicio tras generar y tras resetear.
- Temas (RF-09): inicio en `Light`; cambiar a `Dark` y volver, varias veces; marcas del menú; cambiar viendo otro mes, con ajustes pendientes y con un error visible; hoy y semana seleccionada superpuestos; colores y leyenda; menús, tooltips, diálogos y foco; tamaños inicial, mínimo y maximizado; escalas de 100 %, 125 %, 150 % y 200 % cuando estén disponibles; `Generate` y `Reset` en ambos temas; ejecución desde el JAR.

Ejecutar pruebas puras en CI/headless; registrar verificaciones visuales pendientes si no hay entorno gráfico.

### 9.5. Pruebas de temas

- Instalación de ambos temas, recursos presentes, mismas claves en los dos archivos de color, valores por defecto completos y una sola fuente de valores tras instalaciones repetidas.
- Cambio de tema y regreso a `Light` con los valores claros; tema activo como operación nula; cambios repetidos estables.
- Contraste calculado con los colores cargados de cada tema según RNF-09.
- Celdas, bordes de hoy, nombres de días, leyenda, flechas, indicador del ciclo y mensajes adoptan el nuevo tema; la geometría de todos los componentes es idéntica en ambos temas.
- Conservación de ciclo, selección, mes, semana enfocada, spinners (incluido el texto sin confirmar), mensaje y su gravedad, operaciones en curso y botones; ningún archivo cambia y no se duplican listeners. `Reset` no cambia el tema. Una operación que termina después de un cambio usa el tema activo.
- Un fallo de instalación simulado restaura el tema anterior, su opción del menú y el estado.

## 10. Criterios de aceptación del MVP

- [x] Compila con Maven y Java 25 LTS; conserva licencia MIT.
- [x] Calendario amplio, 42 celdas, domingo a sábado, interfaz íntegramente en inglés.
- [x] Sábado y domingo visualmente desactivados sin color laboral, pero permiten interacción de fila.
- [x] Hover tenue de fila completa y selección única persistente, sin selección de días ni entrada de fecha manual.
- [x] Patrones 3×1 y 2×2 configurables; fila seleccionada identifica la primera semana presencial.
- [x] El ciclo se aplica solo al generar y se calcula correctamente hacia pasado y futuro.
- [x] Navegación, leyenda, indicador de hoy y estados visuales funcionan y conservan selección por fecha.
- [x] Archivo inicial creado y último ciclo válido recuperado automáticamente tras reiniciar.
- [x] Reset limpia ciclo, selección y archivo de referencia; reiniciar no revive el ciclo.
- [x] Entradas inválidas y errores de escritura conservan la configuración activa anterior.
- [x] Pruebas automatizadas relevantes pasan; verificaciones visuales informadas; README documenta uso, ejecución y archivo local.

## 11. Plan de desarrollo incremental

El MVP se desarrollará en ocho fases ordenadas por dependencia. Cada fase debe producir un incremento verificable y mantener el proyecto compilable. La lógica de negocio se implementará y probará antes de conectarla con Swing; la persistencia se integrará una vez que el flujo de interacción funcione en memoria.

Este plan organiza los requisitos ya definidos; no introduce nuevas funcionalidades ni modifica los criterios de aceptación de la sección 10. Las fases intermedias pueden carecer de funcionalidades previstas para fases posteriores y no constituyen por sí solas el MVP terminado.

### 11.1. Fase 1 — Inicialización y revisión del proyecto

**Objetivo:** disponer de una base Maven reproducible sobre el repositorio existente.

**Tareas:**

- [x] Revisar `AGENTS.md`, esta especificación, el árbol de archivos, el POM y el estado de Git antes de modificar código.
- [x] Verificar que Maven utiliza JDK 25 y configurar `maven.compiler.release=25`, UTF-8 y packaging JAR.
- [x] Revisar las versiones de plugins Maven y la configuración de pruebas; usar versiones compatibles con Java 25 y JUnit Jupiter como dependencia de pruebas.
- [x] Conservar el namespace existente, `LICENSE` (MIT), `.gitignore`, README y cualquier trabajo previo del usuario. Incorporar los metadatos MIT en el POM.
- [x] Establecer la estructura estándar `src/main/java` y `src/test/java`, con los paquetes necesarios a medida que se implementen las clases.
- [x] Revisar el código de ejemplo del arquetipo Maven y eliminarlo o sustituirlo cuando deje de ser necesario; no borrar código funcional existente.

**Entregable:** proyecto Maven base con configuración de compilación y pruebas reproducibles.

**Criterios de aceptación:** `mvn -version` identifica Java 25; `mvn clean verify` termina correctamente; no hay dependencias externas de ejecución ni cambios a la licencia. Registrar cualquier impedimento del entorno.

### 11.2. Fase 2 — Modelo de dominio y cálculo del ciclo

**Objetivo:** implementar el motor de cálculo independientemente de la interfaz y del almacenamiento.

**Tareas:**

- [x] Implementar `WorkMode` con `REMOTE` y `ON_SITE`.
- [x] Implementar `WorkSchedule` como modelo inmutable y validar referencia dominical, cantidades entre 1 y 52 y fechas de consulta no nulas.
- [x] Implementar el algoritmo de la sección 5 con `LocalDate`, `ChronoUnit.WEEKS` y `Math.floorMod`.
- [x] Implementar pruebas unitarias T01–T16, incluyendo patrones 3×1, 2×2, límites, fechas anteriores y posteriores, y transiciones de año.

**Entregable:** dominio funcional, sin dependencias de Swing ni de E/S, acompañado de sus pruebas.

**Criterios de aceptación:** pasan T01–T16 y `mvn clean verify`; la referencia siempre identifica la primera semana presencial y el cálculo funciona en ambos sentidos sin almacenar historiales.

**Requisitos asociados:** RF-02, RF-03 (validación y cálculo), sección 5, RNF-04, RNF-05 y RNF-07.

### 11.3. Fase 3 — Modelo del calendario mensual

**Objetivo:** generar las fechas y las identidades de las semanas sin depender de componentes gráficos.

**Tareas:**

- [x] Representar el mes visible mediante `YearMonth` y generar exactamente 42 fechas consecutivas, desde el domingo anterior o coincidente con el primer día del mes.
- [x] Identificar cada fila por su domingo real y distinguir días del mes visible, días adyacentes y fines de semana.
- [x] Extraer una clase auxiliar únicamente si facilita la reutilización y las pruebas; no duplicar la lógica del dominio.
- [x] Verificar navegación entre meses y años y cubrir T17–T20 con pruebas automatizadas sobre la lógica de fechas.

**Entregable:** lógica de generación del calendario comprobable sin entorno gráfico.

**Criterios de aceptación:** todas las semanas tienen siete fechas de domingo a sábado; se representan correctamente meses de 28 a 31 días, años bisiestos y semanas compartidas entre meses o años. Pasan las pruebas de las fases anteriores y T17–T20.

**Requisitos asociados:** RF-04, RF-06 (fechas), sección 6.3, RNF-04 y RNF-07.

### 11.4. Fase 4 — Interfaz base y calendario neutral

**Objetivo:** disponer de una primera ventana Swing ejecutable y de un calendario mensual navegable, todavía sin aplicar un ciclo laboral.

**Tareas:**

- [x] Implementar `Main`, `MainFrame` y `CalendarPanel` respetando las responsabilidades de la sección 7.
- [x] Crear la ventana en el EDT y construir los paneles con layout managers estándar, sin posiciones absolutas.
- [x] Mostrar la cuadrícula de seis filas y siete columnas con encabezados ingleses de `Sun` a `Sat`, fechas y días adyacentes atenuados.
- [x] Mostrar sábado y domingo en estilo neutro y el indicador de hoy independientemente de la modalidad.
- [x] Implementar `Previous month`, `Next month` y `Today`; mostrar el mes actual al iniciar esta versión intermedia.
- [x] Comprobar el comportamiento al redimensionar y maximizar la ventana y que los textos visibles estén en inglés.

**Entregable:** aplicación Swing inicial, calendario neutral y navegación funcional.

**Criterios de aceptación:** la aplicación inicia y permite navegar sin errores; la cuadrícula mantiene sus 42 celdas y se ajusta a la ventana; los fines de semana aparecen visualmente desactivados. Si no hay entorno gráfico, registrar la comprobación manual como pendiente, sin afirmar que se realizó.

**Requisitos asociados:** RF-01 (vista inicial), RF-04, RF-05 (estilos neutrales y hoy), RF-06, RNF-03, RNF-06 y RNF-09.

### 11.5. Fase 5 — Selección semanal e interacción visual

**Objetivo:** elegir una semana completa como referencia pendiente, sin selección individual de fechas.

**Tareas:**

- [x] Implementar hover tenue de las siete celdas de una fila y evitar parpadeos al pasar entre componentes hijos.
- [x] Implementar selección única y persistente de la fila mediante clic y teclado, con un estilo diferente del hover.
- [x] Permitir la interacción desde cualquier celda de la fila, incluidos sábado y domingo, sin cambiar su carácter no laborable.
- [x] Mostrar `Selected week` y su rango en inglés; identificar la selección mediante `LocalDate`, no por índice de fila.
- [x] Conservar la selección al navegar; recuperar su resaltado al volver a una vista que la contenga y limpiar únicamente el hover al reconstruir la cuadrícula.
- [x] Verificar T21–T23 y la navegación por teclado; automatizar las comprobaciones de estado que puedan aislarse de Swing y realizar las visuales manualmente.

**Entregable:** calendario con selección por semana completa, independiente del ciclo aplicado.

**Criterios de aceptación:** hacer clic en cualquier día de una fila produce la misma referencia dominical; hover y selección son distinguibles y no se anulan; la selección persiste entre meses. No existe campo de fecha ni DatePicker.

**Requisitos asociados:** RF-02, RF-04, RF-05, RF-06 y RNF-09.

### 11.6. Fase 6 — Configuración del ciclo e integración del dominio

**Objetivo:** completar el flujo funcional del ciclo laboral en memoria antes de integrar el archivo local.

**Tareas:**

- [x] Incorporar los spinners `Remote weeks` y `On-site weeks`, con valores iniciales 3 y 1 y validación de enteros de 1 a 52.
- [x] Incorporar `Generate`, `Reset`, la leyenda en inglés y la información del ciclo activo.
- [x] Separar la configuración pendiente, la selección y el `WorkSchedule` activo; editar los controles o seleccionar otra semana no debe recalcular automáticamente el ciclo.
- [x] Al generar con datos válidos, aplicar provisionalmente el nuevo ciclo en memoria y redibujar el calendario sin cambiar el mes visible.
- [x] Mostrar los colores remoto/presencial únicamente de lunes a viernes; conservar estilos de fin de semana, selección, hover, fechas adyacentes e indicador de hoy.
- [x] Implementar el reset en memoria, restaurando 3×1, sin selección ni ciclo activo y volviendo al mes actual.
- [x] Verificar T24 en su parte de estado en memoria, T25, entradas inválidas y navegación en ambos sentidos con ciclos activos.

**Entregable:** flujo funcional completo de visualización y cálculo en memoria, apto para demostración intermedia.

**Criterios de aceptación:** los patrones 3×1 y 2×2 se generan seleccionando una sola semana; las ediciones pendientes no cambian los colores laborales hasta `Generate`; el reset devuelve la vista al estado inicial. La persistencia y su garantía de guardado antes de aplicar se completan obligatoriamente en la fase 7; esta versión intermedia no satisface todavía RF-03, RF-07 ni RF-08 en su totalidad.

**Requisitos asociados:** RF-02, RF-03, RF-05, RF-06 y RF-07 (partes en memoria).

### 11.7. Fase 7 — Persistencia local y restauración del ciclo

**Objetivo:** conservar y recuperar el último ciclo válido mediante el archivo de configuración, con manejo seguro de errores.

**Tareas:**

- [x] Implementar `ScheduleConfigStore` (renombrada `ApplicationConfigStore` en 11.11) con ruta inyectable, `java.util.Properties`, `java.nio.file` y `schemaVersion=1`.
- [x] Crear el directorio y archivo inicial cuando no existan, y validar la configuración cargada según RF-08.
- [x] Integrar la restauración de spinners, referencia y ciclo activo al iniciar; mostrar el mes actual y no exigir `Generate`.
- [x] Sustituir la aplicación provisional en memoria de la fase 6 por el flujo definitivo: validar, guardar y únicamente tras el éxito aplicar el ciclo o resetear el estado.
- [x] Escribir mediante archivo temporal y reemplazo seguro; preservar el ciclo anterior y reportar errores sin sobrescribir silenciosamente configuraciones inválidas durante la carga.
- [x] Ejecutar E/S fuera del EDT y actualizar la interfaz en el EDT; impedir operaciones simultáneas de guardado y reset, y evitar guardar cambios pendientes o navegación.
- [x] Implementar T26–T31 usando directorios temporales y completar la verificación de T24 respecto al archivo.

**Entregable:** aplicación integrada con almacenamiento local en `~/.hybrid-work-calendar/config.properties` y pruebas de persistencia.

**Criterios de aceptación:** primer inicio crea la configuración; reiniciar restaura el último ciclo; reset persistido no revive el ciclo anterior; errores de lectura o escritura se informan conforme a RF-08; los estados pendiente y activo no se confunden. Las pruebas no modifican el home real del usuario.

**Requisitos asociados:** RF-01, RF-03, RF-07, RF-08, RNF-02, RNF-03 y RNF-08.

### 11.8. Fase 8 — Verificación integral y documentación

**Objetivo:** cerrar el MVP comprobando todos los requisitos y proporcionando instrucciones reproducibles para usuarios y colaboradores.

**Tareas:**

- [x] Ejecutar `mvn clean verify` con Java 25 y revisar el resultado de todas las pruebas automatizadas y las regresiones de fases anteriores.
- [x] Ejecutar la verificación manual de la sección 9.4 en un escritorio gráfico cuando esté disponible y registrar resultados y comprobaciones pendientes.
- [x] Revisar los criterios de aceptación de la sección 10, las convenciones de `AGENTS.md` y la ausencia de dependencias de ejecución externas.
- [x] Verificar que el JAR generado puede ejecutarse con el JDK requerido y documentar el comando real de lanzamiento en el README.
- [x] Actualizar el README con descripción, requisitos, compilación, pruebas, ejecución, uso del calendario, patrones de ejemplo, licencia MIT y ubicación/formato/recuperación del archivo local.
- [x] Revisar el diff final: evitar archivos generados, configuraciones personales, cambios no solicitados o funcionalidades fuera del alcance.

**Entregable:** MVP verificable, código fuente, pruebas y documentación de uso y desarrollo.

**Criterios de aceptación:** se cumplen todos los criterios de la sección 10; las pruebas automatizadas pasan; las comprobaciones visuales se han realizado o están claramente identificadas como pendientes. No declarar el MVP completamente validado mientras existan comprobaciones obligatorias pendientes o defectos que incumplan los requisitos.

**Estado:** completada. El MVP, junto con las iteraciones posteriores de las secciones 11.10 a 11.15, se publicó como versión 0.1.0 (sección 11.14).

### 11.9. Flujo de trabajo y control de avance

Aplicar estas reglas junto con `AGENTS.md`:

1. Antes de iniciar una fase, revisar el estado real del repositorio y los criterios de la fase anterior. Si una tarea ya está implementada correctamente, verificarla en lugar de reescribirla.
2. Presentar el objetivo, tareas y archivos afectados de la fase solicitada. Resolver las contradicciones materiales antes de implementar.
3. Implementar únicamente el alcance de la fase autorizada, incluyendo sus pruebas. No adelantar funcionalidades posteriores salvo ajustes mínimos necesarios para mantener la arquitectura y la compilación.
4. Ejecutar `mvn clean verify` al concluir la fase y las comprobaciones específicas correspondientes. No presentar pruebas no ejecutadas como exitosas.
5. Informar qué se implementó, qué archivos cambiaron, qué pruebas se ejecutaron y sus resultados, qué criterios se cumplen y qué limitaciones o tareas quedan pendientes. Marcar las casillas de este plan solo si las tareas se han completado y verificado.
6. Presentar el incremento para revisión del usuario antes de avanzar a la fase siguiente, salvo que el usuario autorice explícitamente varias fases en una misma tarea. No hacer commits ni push sin autorización, conforme a `AGENTS.md`.

Una fase se considera cerrada cuando sus entregables y criterios se cumplen y el usuario ha autorizado avanzar. Si un bloqueo impide verificar un criterio, documentarlo y dejarlo pendiente; no ocultarlo ni eliminar pruebas para obtener una compilación exitosa.

### 11.10. Iteración posterior al MVP — Soporte de temas claro y oscuro

**Objetivo:** ofrecer los temas `Light` y `Dark` y cambiar entre ellos en ejecución sin alterar el estado ni la configuración (RF-09), como base de un futuro sistema de preferencias.

**Tareas:**

- [x] Etapa 1: enum `ApplicationTheme`, instalación de ambos temas en `Appearance`, `FlatDarkLaf.properties` y validación de los valores por defecto de ambos temas, con pruebas.
- [x] Etapa 2: paleta oscura con estados de hover, pulsación, foco, días adyacentes, sin ciclo, mensajes y superposiciones; contraste validado según RNF-09; tema claro sin cambios.
- [x] Etapa 3: cambio en ejecución con refresco de presentación de los componentes propios, conservación del estado y recuperación ante fallos, con pruebas de componentes y de estado.
- [x] Etapa 4: barra de menú `View → Appearance` con opciones excluyentes sincronizadas con el tema instalado; el tamaño mínimo de la ventana suma la altura de la barra de menú para no recortar el calendario.
- [x] Etapa 5: suite completa, verificación gráfica de ambos temas, cambios repetidos, escalas y tamaños, JAR ejecutable y documentación.

**Criterios de aceptación:** se inicia con el tema claro existente; ambos temas se eligen en `View → Appearance` y cambian sin reiniciar; todos los componentes adoptan el tema sin colores residuales; el estado y los ajustes pendientes se conservan; `Reset` no cambia el tema; el cambio no modifica el ciclo guardado; los cambios repetidos son estables; ambos temas son utilizables en los tamaños admitidos; las pruebas pasan y el JAR funciona.

**Fuera de alcance de esta iteración:** persistencia del tema u otras preferencias, detección del tema del sistema, opción `System`, temas adicionales, editores de temas y diálogos de preferencias.

### 11.11. Iteración posterior al MVP — Persistencia de la preferencia de apariencia

**Objetivo:** guardar el tema elegido y restaurarlo al iniciar (RF-10), sin alterar el ciclo laboral ni el comportamiento existente.

**Tareas:**

- [x] `ThemePreference` en `config`; `ApplicationTheme` asocia cada valor con su look and feel.
- [x] `ScheduleConfigStore` pasa a `ApplicationConfigStore`: lee el tema con el ciclo y guarda ciclo o tema leyendo el archivo actual y conservando el resto; `ConfigLoadResult` informa el tema y su advertencia.
- [x] Arranque: carga única fuera del EDT, instalación del tema guardado antes de crear la ventana y alternativa `Light`.
- [x] Guardado del tema tras un cambio correcto, sin escrituras redundantes, con reintento y mensajes de error en inglés; operaciones serializadas en el ejecutor existente.
- [x] Pruebas de persistencia, arranque y cambio dinámico; verificación en la ventana real desde el JAR; documentación.

**Criterios de aceptación:** se restaura el último tema guardado sin parpadeo; `Light` sigue siendo el predeterminado; cambiar el tema no modifica el ciclo; `Generate` y `Reset` conservan el tema; los archivos anteriores siguen funcionando; los errores de persistencia se gestionan; los cambios rápidos no pierden configuración; la E/S no bloquea el EDT.

**Fuera de alcance:** temas adicionales, detección del tema del sistema, colores personalizados, ventana de preferencias, persistencia del tamaño o posición de la ventana y del último mes visitado.

### 11.12. Iteración posterior al MVP — Identidad visual e icono de la aplicación

**Objetivo:** establecer el icono oficial de Hybrid Work Calendar (un calendario con una casa en una sección verde, trabajo remoto, y un edificio de oficinas en una sección naranja, trabajo presencial), integrarlo en la ventana y dejar sus recursos preparados para el futuro empaquetado, sin cambiar funcionalidades.

**Tareas:**

- [x] SVG original y editable (`app-icon.svg`) y versión simplificada de 16 píxeles (`app-icon-16.svg`), con la paleta `#263548`, `#F8FAFC`, `#64748B`, `#48A879`, `#DB9147` y `#FFFFFF`, sin texto, imágenes ni referencias externas.
- [x] PNG de 16, 32, 48, 64, 128, 256 y 512 píxeles con transparencia, renderizados desde los SVG.
- [x] `ApplicationIcons` y `Window#setIconImages` en `MainFrame`, con tolerancia a recursos ausentes o inválidos.
- [x] Pruebas de existencia, dimensiones, transparencia, paleta, SVG autocontenidos y carga con recursos ausentes o inválidos, sin ventanas.
- [x] Encabezado del README con el icono y documentación de los recursos y de su regeneración.

**Criterios de aceptación:** la casa y el edificio son reconocibles también a 16 y 32 píxeles; el icono es el mismo en ambos temas; los recursos se incluyen en el JAR; no se añaden dependencias; las pruebas pasan.

**Fuera de alcance:** archivos `.ico` e `.icns`, `jpackage`, instaladores, archivos `.desktop`, pantalla de inicio, ventana About, icono de bandeja del sistema y cambios en la paleta del calendario.

### 11.13. Iteración posterior al MVP — Empaquetado nativo e integración con el sistema operativo

**Objetivo:** instalar, ejecutar y desinstalar Hybrid Work Calendar en Ubuntu y distribuciones basadas en Debian como una aplicación de escritorio convencional, sin que el usuario necesite Java ni Maven, y sin cambiar su comportamiento.

**Decisiones:**

- Herramientas del JDK: `jpackage` (imagen de aplicación y paquete `.deb`) con el runtime que crea por defecto mediante `jlink`. El proyecto sigue sin `module-info.java` y sin plugins de Maven para `jpackage`; `mvn clean verify` no necesita herramientas de empaquetado.
- Scripts Bash en `packaging/linux/` (`build-app-image.sh`, `build-deb.sh` y `common.sh`): ejecutan `mvn clean verify`, leen la versión de `target/maven-archiver/pom.properties`, copian solo el JAR sombreado (verificado por contener FlatLaf) a `target/jpackage/input` y dejan todos los resultados en `target/jpackage/`. No requieren root ni instalan nada.
- Versión del paquete: la versión de Maven con el primer `-` convertido en `~` (y los demás en `.`): `0.1.0-SNAPSHOT` → `0.1.0~SNAPSHOT`, anterior a `0.1.0` según Debian; una versión estable no cambia.
- Metadatos: aplicación `Hybrid Work Calendar`, paquete `hybrid-work-calendar`, proveedor `LRSegura`, licencia MIT, sección `utils`, categorías `Office;Calendar;` (una sola categoría principal, para no duplicar la entrada en menús por categorías), sitio del repositorio. Sin correo de mantenedor inventado: `DEB_MAINTAINER_EMAIL` permite indicarlo; si no, queda el valor por defecto de `jpackage`.
- Entrada `.desktop` de `jpackage`, personalizada mediante `--resource-dir` solo para añadir `Keywords` y `StartupWMClass`. AWT nombra la clase de ventana X11 según la clase principal (`com-github-lrsegura-hybridworkcalendar-Main`, verificado con `xprop` en la aplicación empaquetada); sin esa clave, GNOME no asocia la ventana al lanzador. No se usa reflexión sobre APIs internas.
- Icono: `app-icon-512.png` para el lanzador (`--icon`); la ventana conserva `ApplicationIcons` y `setIconImages()`.
- La instalación y la desinstalación no tocan `~/.hybrid-work-calendar/config.properties`.

**Fuera de alcance:** instaladores de Windows y macOS, RPM, AppImage, Flatpak, Snap, GraalVM Native Image, actualizaciones automáticas, firma de código, publicación automática de versiones (añadida después en 11.14), reducción del runtime y cambios funcionales o de interfaz.

### 11.14. Iteración posterior al MVP — Integración continua y preparación de versiones

**Objetivo:** compilar y probar automáticamente cada cambio, y generar, verificar y publicar en GitHub Releases los archivos de cada versión a partir de una etiqueta creada manualmente, sin cambiar la aplicación.

**Decisiones:**

- `ci.yml`: push a `main` y `feature/**`, pull requests a `main` y ejecución manual; Ubuntu 24.04, Temurin 25 con caché de Maven (`actions/setup-java`), `mvn --batch-mode --no-transfer-progress clean verify` (pruebas headless), permisos de solo lectura, concurrencia por rama o pull request que cancela ejecuciones obsoletas salvo en `main`. Sin empaquetado ni publicación. Acciones fijadas por SHA de commit.
- `release.yml`: se ejecuta con etiquetas `v*` (publica), manualmente (simulacro, con etiqueta opcional a validar) y en pull requests que cambian el empaquetado, `pom.xml`, `CHANGELOG.md` o el propio workflow (simulacro). Tres jobs: `validate` (etiqueta, versión y commit en `main`), `build` (pruebas, archivos de la versión, verificación, notas, artefacto) y `publish` (único con `contents: write`, solo para una etiqueta empujada). La versión se publica como borrador con todos los archivos y se hace pública después; no reemplaza versiones existentes. `GITHUB_TOKEN` sin token personal.
- Maven es la única fuente de versión (leída con `maven-help-plugin` 3.5.1 fijado). La etiqueta debe ser `v<MAJOR>.<MINOR>.<PATCH>` sin ceros a la izquierda ni sufijos, igual a la versión del POM sin `v`; se rechazan `-SNAPSHOT` y etiquetas mal formadas, y se exige en `CHANGELOG.md` una entrada `## [<versión>] - AAAA-MM-DD` con fecha válida. El build no modifica el POM ni crea etiquetas.
- `packaging/release/` reutiliza los scripts de `packaging/linux/` y copia cada resultado fuera de `target/` antes del siguiente `mvn clean`. Archivos: `hybrid-work-calendar_<versión>_<arquitectura>.deb`, `hybrid-work-calendar_<versión>_linux_<arquitectura>.tar.gz` (carpeta `Hybrid Work Calendar/` de `jpackage` intacta), `hybrid-work-calendar-<versión>.jar` (el mismo JAR que contiene el `.deb`) y `SHA256SUMS`; arquitectura de `dpkg --print-architecture`.
- `CHANGELOG.md` en formato Keep a Changelog, con `Unreleased` y la entrada planificada de 0.1.0; las notas de la versión se generan desde él.

**Tareas:**

- [x] Workflow de CI y workflow de release con validación, simulacro y publicación protegida.
- [x] Scripts de generación, verificación, validación de versión y notas de la versión.
- [x] `CHANGELOG.md` y documentación en el README (CI, automatización, versionado, compilación local, descarga, instalación, archivo portable, JAR, sumas de verificación y procedimiento de publicación).
- [x] Validaciones locales: build, rechazo por etiqueta distinta, SNAPSHOT y etiquetas mal formadas, archivos y sumas de una versión 0.1.0 simulada, fallo del empaquetado, conservación de los archivos y fallo del build ante una prueba fallida.
- [x] Verificar la ejecución de CI y del simulacro de release en GitHub Actions: CI en push y en el pull request #7, y simulacro del pull request #7 (archivos generados y verificados en el runner, publicación omitida). Para ello, el runner instala las fuentes DejaVu, Maven reintenta las descargas limitadas por Maven Central (HTTP 429) y los spinners toman la altura común de los controles con cualquier fuente.
- [x] Primera versión `v0.1.0`, creada manualmente por el responsable del proyecto: etiqueta `v0.1.0` sobre el commit de `main` que fija la versión 0.1.0, workflow de release completado y GitHub Release publicada el 2026-12-14 con el `.deb`, el `.tar.gz`, el JAR y `SHA256SUMS`.

**Fuera de alcance:** incrementos automáticos de versión, bots de release, versiones preliminares (`-rc`), firma de archivos, publicación en repositorios APT, instaladores de Windows y macOS.

### 11.15. Iteración posterior al MVP — Endurecimiento previo a la primera versión

**Objetivo:** completar la infraestructura de versiones antes de publicar 0.1.0, sin cambiar la aplicación, la versión del POM ni la entrada 0.1.0 de `CHANGELOG.md`.

**Decisiones:**

- `release-notes.sh` conserva la extracción del changelog: una versión SNAPSHOT usa la entrada de la versión a la que conduce y, si no tiene cambios, `Unreleased`. Si ninguna documenta cambios, la versión SNAPSHOT (compilación de desarrollo, por ejemplo justo después de publicar una versión) genera las notas con el texto `No changes documented yet. This is a development build.`. Una versión estable sin cambios en su propia entrada sigue fallando y nunca usa `Unreleased`. Las validaciones de etiqueta, versión, fecha, archivos y publicación no cambian.
- `packaging/release/test-release-notes.sh`: pruebas de regresión en Bash que copian el script y `common.sh` a un proyecto temporal con un `CHANGELOG.md` propio (SNAPSHOT y estable, con y sin cambios, entrada vacía, estable con cambios solo en `Unreleased` y archivo de la versión ausente). No leen ni modifican el `CHANGELOG.md` real. CI las ejecuta como un paso del job `Build and test (JDK 25)`, de modo que el check obligatorio las cubre.
- `.github/dependabot.yml` (versión 2): solo el ecosistema `github-actions` en `/`, semanal los lunes a las 09:00 (`America/Santo_Domingo`), como máximo cinco pull requests abiertos y prefijo de commit `ci`. Dependabot mantiene las acciones fijadas por SHA y actualiza el comentario de versión. No se configuran actualizaciones de Maven ni fusión automática: cada pull request se revisa y debe pasar CI.
- Protección recomendada de `main` (configuración del repositorio en GitHub, no un archivo): pull request obligatorio con conversaciones resueltas, check obligatorio `Build and test (JDK 25)` con la rama actualizada, sin force push ni borrado y sin excepciones. Las aprobaciones obligatorias pueden añadirse cuando haya más de un responsable.

**Tareas:**

- [x] Notas de versión para compilaciones de desarrollo sin cambios documentados, con pruebas de regresión en CI.
- [x] Configuración de Dependabot para GitHub Actions.
- [x] Documentación en README, AGENTS.md y esta especificación.
- [x] Comprobar la protección de `main`: el 2026-12-14 la API de GitHub mostraba activo el ruleset `Protect main` sobre la rama por defecto, sin excepciones, con borrado y force push bloqueados, pull request obligatorio (0 aprobaciones, conversaciones resueltas) y el check `Build and test (JDK 25)` obligatorio con la rama actualizada.
- [x] Verificar en GitHub Actions la ejecución de CI con el nuevo paso: 10 de 10 comprobaciones y 405 pruebas en el pull request #8.
- [ ] Verificar la primera ejecución de Dependabot (hasta el 2026-12-14 no había abierto ningún pull request).

**Fuera de alcance:** actualizaciones de dependencias Maven, fusión automática, cambios en la aplicación y publicación de 0.1.0.

### 11.16. Inicio de la versión de desarrollo 0.2.0

**Objetivo:** preparar el repositorio para el siguiente ciclo de desarrollo después de publicar 0.1.0, sin cambiar la aplicación, los workflows, la etiqueta `v0.1.0` ni su GitHub Release.

**Tareas:**

- [x] Versión del POM `0.2.0-SNAPSHOT`, sin cambios de dependencias ni plugins.
- [x] `CHANGELOG.md`: las entradas de Dependabot y de las notas de versión de desarrollo, ya incluidas en 0.1.0, pasan a su entrada; `Unreleased` queda vacía y su enlace compara `v0.1.0` con `HEAD`.
- [x] README y AGENTS.md: archivos de las compilaciones de desarrollo (`0.2.0-SNAPSHOT`, `0.2.0~SNAPSHOT`) y ejemplos del procedimiento de publicación para la próxima versión; las instrucciones de descarga siguen describiendo la versión publicada 0.1.0.

El contenido de la versión 0.2.0 no está definido: cualquier funcionalidad nueva requiere una solicitud explícita del usuario (sección 12).

## 12. Evolución posible (no comprometida)

- Vista anual de doce meses.
- Indicador de la próxima semana presencial y cuenta regresiva.
- Selector directo de mes y año.
- Exportación a PDF o ICS.
- Temas adicionales, detección del tema del sistema y colores personalizados.
- Preferencias adicionales (tamaño o posición de ventana, último mes visitado) en el archivo local existente.
- Excepciones por feriados, vacaciones o cambios de ciclo a partir de una fecha determinada.

Ninguna de estas mejoras debe añadirse de forma automática al MVP.
