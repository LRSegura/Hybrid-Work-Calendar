# AGENTS.md — Hybrid Work Calendar

## 1. Propósito de este archivo

Este archivo proporciona contexto e instrucciones de trabajo para Codex y cualquier otro agente de desarrollo que opere sobre este repositorio. Léelo antes de planificar, modificar o generar código.

Estas instrucciones se aplican al proyecto completo, salvo que existan instrucciones más específicas para un subdirectorio o una solicitud explícita del usuario que cambie el alcance. Respeta siempre las instrucciones de mayor prioridad del entorno de ejecución.

## 2. Contexto del proyecto

Hybrid Work Calendar es una aplicación Java de escritorio que ayuda al usuario a identificar sus semanas de trabajo remoto y presencial mediante un calendario mensual.

El patrón actual es 3×1: una semana presencial seguida de tres remotas, de manera repetitiva. La aplicación debe admitir otros patrones, como 2×2, sin cambios en el código. El usuario proporciona las cantidades de semanas y selecciona una fila completa del calendario como primera semana del bloque presencial. El domingo de esa fila identifica la referencia. A partir de ella se calcula la modalidad hacia el pasado y el futuro. Sábado y domingo son no laborables y se muestran desactivados visualmente, pero permiten la interacción con la fila.

No es una aplicación de gestión de citas, asistencia, recursos humanos ni planificación de eventos. Es un visualizador local de un ciclo laboral repetitivo, con persistencia local del último ciclo aplicado y del tema elegido, sin base de datos.

## 3. Fuentes de verdad

- `SPECIFICATION.md`: requisitos funcionales, reglas de negocio, alcance, arquitectura propuesta y criterios de aceptación. Léelo antes de implementar cualquier funcionalidad.
- `AGENTS.md`: convenciones técnicas, restricciones y flujo de trabajo del agente.
- `README.md`: instrucciones de uso, construcción y ejecución, que deben mantenerse alineadas con el código real.
- Código y pruebas existentes: describen el estado actual de la implementación; no sustituyen los requisitos si existe una discrepancia.

Si una instrucción explícita del usuario modifica un requisito, actualiza también la documentación afectada cuando corresponda. No resuelvas silenciosamente contradicciones que cambien reglas de negocio importantes. Si hay una decisión menor y reversible que no impide avanzar, aplica la opción más sencilla y documenta la suposición.

## 4. Stack y restricciones

- Java 25 LTS como versión objetivo y requisito de ejecución; usar `maven.compiler.release=25`.
- Swing y AWT para la interfaz gráfica.
- `java.time` para las fechas y el ciclo laboral.
- Maven como build tool, packaging JAR. Respetar el namespace existente.
- Repositorio público bajo licencia MIT; conservar `LICENSE` e incluir metadatos de licencia en el POM.
- JUnit Jupiter permitido únicamente como dependencia de pruebas.
- FlatLaf (`com.formdev:flatlaf`) es la única dependencia de ejecución permitida, autorizada por el usuario después del MVP para la apariencia (temas FlatLaf Light y FlatLaf Dark, empaquetados en un JAR autocontenido con Maven Shade). No añadir otras dependencias de ejecución externas.
- No utilizar Spring Boot, Quarkus, JavaFX, frameworks web, ORM, bases de datos ni servicios externos.
- Persistir únicamente el ciclo válido y el tema elegido en `~/.hybrid-work-calendar/config.properties`, con `java.util.Properties` y `java.nio.file`; no usar bases de datos, serialización de objetos ni `java.util.prefs.Preferences`.
- No realizar conexiones de red desde la aplicación.
- Priorizar APIs estándar del JDK y una arquitectura pequeña, fácil de comprender y mantener.

Java 25, Maven y MIT son decisiones confirmadas. Si ya existe código, inspecciona el POM y preserva su namespace. No migres de tecnologías ni actualices versiones principales sin una justificación y autorización adecuadas.

## 5. Arquitectura esperada

Mantener una separación sencilla entre dominio e interfaz:

| Clase | Responsabilidad |
| --- | --- |
| `Main` | Arranque de la aplicación en el EDT. |
| `WorkMode` | Enum con `REMOTE` y `ON_SITE`. |
| `WorkSchedule` | Configuración inmutable y cálculo del ciclo, sin dependencias Swing/AWT. |
| `CalendarMonth` | Fechas del mes visible (42 fechas, filas identificadas por su domingo), sin Swing ni modalidades. |
| `Appearance` | Única clase que instala un look and feel: tema guardado (o Light como alternativa) en el EDT antes de crear componentes, y cambio de tema en ejecución con validación, refresco y recuperación ante fallos. Registra los recursos de `ui/theme`. No lee ni escribe archivos. |
| `ApplicationTheme` | Enum con `LIGHT` y `DARK` y su look and feel FlatLaf. |
| `ApplicationIcons` | Carga los PNG del icono de `ui/icons` desde el classpath con `ImageIO`; omite con una advertencia los ausentes o ilegibles. |
| `MainFrame` | Ventana principal (título, icono, tamaño, cierre y barra de menú); contiene `MainPanel`. |
| `MainMenuBar` | Menú `View → Appearance → Light/Dark`, sincronizado con el tema instalado. |
| `MainPanel` | Contenido de la ventana: entrada, validación, navegación y coordinación del estado pendiente, activo y persistido. Es un panel para poder probarlo sin entorno gráfico. |
| `CalendarPanel` | Representación de fechas, modalidades, hover y selección de filas; comunica la semana elegida. |
| `ApplicationConfigStore` | Lectura, validación y escritura segura del archivo local (ciclo y tema); único responsable de escribirlo; cada guardado conserva las entradas que no cambia; ruta inyectable, sin dependencia de Swing. |
| `ThemePreference` | Enum `LIGHT`/`DARK` del tema guardado, en `config`, sin Swing ni FlatLaf. |

Usar paquetes `domain`, `ui` y `config` debajo del namespace del proyecto. Para un proyecto Maven nuevo, utilizar `src/main/java` y `src/test/java`. El namespace propuesto es `com.github.lrsegura.hybridworkcalendar`; preservar el del repositorio si ya está definido.

Se permiten clases auxiliares pequeñas cuando reduzcan duplicación o faciliten las pruebas. No incorporar capas de repositorio o servicios de infraestructura adicionales, contenedores de inyección de dependencias, buses de eventos o interfaces genéricas sin un caso de uso real.

No duplicar el algoritmo de clasificación de fechas en la interfaz. `CalendarPanel` debe delegar en `WorkSchedule` y limitarse a la presentación y construcción de la cuadrícula.

## 6. Reglas de negocio que no deben alterarse

1. Las semanas del calendario comienzan el domingo y terminan el sábado; los días laborables son lunes a viernes.
2. La referencia (`referenceWeekStart`) es el domingo de la fila seleccionada, identificador de la primera semana del bloque presencial. No se seleccionan días individuales ni se introduce una fecha en un campo de texto.
3. El ciclo comienza con todas las semanas presenciales, seguido de todas las remotas. Para 2×2 se selecciona únicamente la primera fila presencial.
4. En la notación 3×1, el primer número corresponde a semanas remotas y el segundo a presenciales.
5. Clasificar semanas pasadas y futuras, incluidas las que atraviesan meses o años.
6. Usar `Math.floorMod`, no `%` por sí solo, para desplazamientos negativos.
7. No almacenar un historial de fechas; calcular bajo demanda con `ChronoUnit.WEEKS` entre domingos.
8. Validar cantidades enteras de 1 a 52 y referencias no nulas que sean domingos.
9. Los fines de semana no tienen color laboral en la interfaz; el dominio puede clasificarlos por su semana. No modelar vacaciones, feriados ni excepciones. No deshabilitar la interacción de fila sobre fines de semana.
10. La selección pendiente y los spinners no cambian el ciclo activo hasta un `Generate` válido y guardado correctamente. Un error conserva el último ciclo activo y no se presenta como éxito.
11. `Reset` guarda el estado sin ciclo y, si tiene éxito, restaura 3×1, limpia selección y hover, y vuelve al mes actual sin colores laborales. Reiniciar no debe recuperar un ciclo eliminado.
12. Al iniciar, restaurar automáticamente el último ciclo válido guardado y su referencia; mostrar el mes actual. No utilizar fechas ilustrativas como valores reales predeterminados.
13. La navegación y el hover no cambian ni guardan el ciclo; la selección se identifica por fecha, no por índice de fila.

### 6.1. Persistencia local

- Ruta: `Path.of(System.getProperty("user.home"), ".hybrid-work-calendar", "config.properties")`. No usar rutas absolutas específicas de un usuario ni el directorio del repositorio.
- Crear el directorio y archivo inicial en el primer arranque. Usar `schemaVersion=1`, `remoteWeeks=3`, `onSiteWeeks=1`, `referenceWeekStart=` como estado sin ciclo, y `theme=LIGHT`. `theme` (`LIGHT`/`DARK`) es opcional: su ausencia equivale a Light, no es un error ni motivo para reescribir el archivo; un valor inválido usa Light con una advertencia registrada y no invalida un ciclo válido. Para un ciclo activo, guardar las cantidades y la referencia dominical ISO-8601 (`yyyy-MM-dd` para fechas habituales).
- Leer y validar todos los campos; ante errores o versión desconocida, mostrar aviso en inglés y abrir vista inicial sin sobrescribir silenciosamente el archivo. Un `Generate` o `Reset` explícito puede reemplazarlo.
- Escribir un archivo temporal en el mismo directorio y reemplazar el destino de forma atómica cuando sea posible, con alternativa documentada si el sistema no admite `ATOMIC_MOVE`. Limpiar temporales; no truncar directamente el archivo válido.
- Guardar inmediatamente al aplicar `Generate` o `Reset` y tras instalar correctamente un tema, no al cerrar ni al modificar controles pendientes. Mantener en memoria el estado anterior si falla el guardado del ciclo; si falla el del tema, mantener el tema en la sesión e informar. `Generate` y `Reset` conservan el tema; guardar el tema conserva el ciclo tal como está en el archivo, y falla sin modificarlo si el archivo es ilegible o de esquema desconocido.
- Leer la configuración una sola vez al iniciar, fuera del EDT y antes de crear la ventana, e instalar el tema guardado antes de construir componentes.
- No guardar tamaño ni posición de ventana, mes visitado, hover, borradores, historial ni datos personales. No introducir sincronización externa.
- Hacer E/S fuera del EDT (por ejemplo `SwingWorker`), serializar operaciones y actualizar Swing en el EDT. No realizar E/S en el dominio ni durante la pintura del calendario.
- Inyectar la ruta en el componente de persistencia y utilizar directorios temporales en pruebas. Nunca modificar la configuración real del usuario al ejecutar tests.
- Documentar en el README la ubicación del archivo, su formato, restauración, reset y tratamiento de errores.

## 7. Convenciones de código

### Lenguaje y nomenclatura

- Código, nombres de clases, métodos, variables, paquetes, enums y archivos Java en inglés.
- Todos los textos de la interfaz en inglés, incluidos botones (`Generate`, `Reset`, `Today`), meses, días, leyendas, tooltips y mensajes; usar `Locale.ENGLISH` y configurar localización de los diálogos estándar cuando sea necesario.
- Clases y enums en `PascalCase`; métodos y variables en `camelCase`; constantes en `UPPER_SNAKE_CASE`; paquetes en minúsculas.
- Preferir nombres descriptivos: `remoteWeeks`, `onSiteWeeks`, `referenceWeekStart`, `selectedWeekStart`, `hoveredWeekStart`, `visibleMonth`, `activeSchedule`.
- Evitar abreviaturas oscuras, nombres genéricos y caracteres acentuados en identificadores Java.

### Diseño y estilo

- Utilizar indentación de cuatro espacios, llaves estilo Java convencional y UTF-8.
- Una clase pública de nivel superior por archivo; mantener imports explícitos, sin comodines salvo que una convención existente lo requiera.
- Preferir campos `private final` y objetos inmutables cuando corresponda.
- Evitar estado global mutable, singletons innecesarios y exposición de campos internos.
- Mantener métodos pequeños y enfocados, sin duplicación de reglas de negocio.
- Usar `LocalDate` y `YearMonth`, no `java.util.Date`, `Calendar` ni fechas convertidas a texto para hacer aritmética del dominio.
- No introducir un campo de fecha manual. Parsear la referencia persistida de forma estricta con `LocalDate.parse` y validar que sea domingo; no normalizar fechas inválidas silenciosamente.
- Manejar errores esperados de entrada explícitamente; no silenciar excepciones ni capturar `Exception` indiscriminadamente.
- No agregar Lombok u otras dependencias para ahorrar código trivial.
- Escribir comentarios que expliquen decisiones no obvias (por ejemplo, `floorMod` para semanas negativas), no comentarios redundantes que repitan lo que hace cada línea.
- Respetar las convenciones y el formato ya existentes si son compatibles con estas instrucciones; evitar reformateos masivos no relacionados.

## 8. Convenciones de Swing

- Crear y mostrar la ventana mediante `SwingUtilities.invokeLater` o `EventQueue.invokeLater`.
- Crear y modificar componentes Swing en el Event Dispatch Thread (EDT).
- Usar `BorderLayout`, `GridLayout`, `FlowLayout` y otros layout managers estándar; evitar `null` layouts y posicionamiento absoluto.
- El calendario principal debe ser un panel mensual grande y redimensionable, no un DatePicker.
- Representar 42 fechas consecutivas en seis filas y siete columnas (Sun–Sat), con encabezados de días en panel independiente.
- Tratar la fila como unidad de interacción: hover tenue de las siete celdas y selección única persistente al hacer clic en cualquier celda, incluidos sábado y domingo. Los componentes hijos deben recibir/delegar eventos correctamente; evitar parpadeo dentro de la misma fila.
- Sábado y domingo deben verse desactivados (neutros), no recibir color laboral ni selección individual. Evitar `setEnabled(false)` si impide los eventos de la fila.
- Diferenciar selección, hover, foco, indicador de hoy y colores base; usar bordes o tintes suaves. No borrar la selección al salir el cursor o navegar; identificarla por el domingo real. Permitir selección por teclado y mostrar el rango seleccionado en inglés.
- La semana debe permanecer visualmente coherente cuando cruza un cambio de mes o de año.
- Usar una leyenda textual, indicar la modalidad además del color cuando sea posible y resaltar el día actual sin reemplazar su color laboral.
- Mantener separados el estado editable de los controles y la configuración activa; confirmar el valor pendiente de los spinners antes de aplicar cambios.
- Al reconstruir la cuadrícula, usar `revalidate()` y `repaint()` cuando corresponda.
- No bloquear el EDT con operaciones costosas. Calcular 42 fechas es ligero; reservar el trabajo en segundo plano para E/S de configuración, no para el cálculo ni la creación ordinaria de celdas.
- Evitar personalizaciones gráficas complejas si los componentes Swing estándar resuelven el requisito.
- Definir colores, radios, tamaños y tipografía en los recursos de tema de FlatLaf (`ui/theme/*.properties`) y aplicarlos con clases de estilo; no dispersar llamadas a `UIManager.put()` ni colores fijos en el código. Escalar con `UIScale` los píxeles de la pintura personalizada y de los espacios de layout, sin escalar dos veces lo que FlatLaf ya escala (bordes de FlatLaf, fuentes, `iconTextGap`).
- Los temas claro y oscuro definen las mismas claves `HybridWorkCalendar.*` (`FlatLightLaf.properties` y `FlatDarkLaf.properties`); lo compartido va en `FlatLaf.properties`. Toda clave de color nueva debe añadirse a ambos archivos y validarse con `CalendarStyle.requireDefaults()` y las pruebas de contraste.
- Icono de la aplicación: `ui/icons/app-icon.svg` es la fuente del diseño y `app-icon-16.svg` su versión simplificada de 16 px; los PNG (16 a 512 px) se regeneran desde ellos con `rsvg-convert` (procedimiento en `README.md`) y se versionan. No renderizar SVG ni añadir bibliotecas para ello en ejecución. El icono es el mismo en todos los temas: no recargarlo ni sustituirlo al cambiar de tema. No modificar el diseño sin regenerar todos los PNG y ejecutar `ApplicationIconsTest`.
- El tema puede cambiar en ejecución: no guardar colores del tema en campos estáticos; un componente que fije colores, iconos, bordes o tamaños medidos con fuentes debe actualizarlos en su método `refreshTheme()`, sin cambiar estado ni ejecutar acciones. No usar `FlatEmptyBorder` ni otros `UIResource` para márgenes propios (Swing los reemplaza al actualizar los delegados); usar `CalendarStyle.padding(...)`.

## 9. Pruebas y comandos

El algoritmo laboral debe poder probarse sin iniciar la interfaz y sin depender de un servidor gráfico. Añadir o actualizar pruebas automatizadas cuando se modifica la lógica.

Cobertura mínima esperada:

- Patrones 3×1 y 2×2, además de valores límite.
- Referencia dominical, semanas anteriores y posteriores, límites entre bloques y transición sábado/domingo.
- Cambios de mes y año, meses bisiestos, meses que ocupan seis filas.
- Validación de cantidades, referencia nula, referencia no domingo y archivo inválido.
- Selección por fila desde cualquier día, fines de semana neutros, hover y navegación sin modificar el estado activo.
- Primer arranque, guardar/cargar, reset persistente, archivo corrupto o versión desconocida, error de escritura y ausencia de guardado de ediciones pendientes; usar `@TempDir`.
- Tema guardado: predeterminado, archivos sin `theme`, valores inválidos, conservación mutua de ciclo y tema, errores de guardado y reintento, cambios consecutivos y arranque con el tema guardado.
- Repetición periódica del ciclo y fechas lejanas a la referencia.

Con JDK 25 activo (`mvn -version`), utilizar desde la raíz:

```bash
mvn clean test
mvn clean package
```

Si existe Maven Wrapper, preferir `./mvnw` en lugar de `mvn`. `mvn clean package` genera un JAR ejecutable autocontenido con Maven Shade, que incluye FlatLaf:

```bash
java -jar target/hybrid-work-calendar-0.2.0-SNAPSHOT.jar
```

Para ejecutar desde las clases compiladas, FlatLaf debe estar en el classpath (ver el comando en `README.md`). Mantener documentado en `README.md` el comando real de ejecución si cambia el empaquetado.

Empaquetado nativo para Linux (opcional, solicitado por el usuario después del MVP), con JDK 25 y, para el `.deb`, `dpkg-deb` y `fakeroot`:

```bash
packaging/linux/build-app-image.sh   # target/jpackage/app-image/Hybrid Work Calendar/
packaging/linux/build-deb.sh         # target/jpackage/deb/hybrid-work-calendar_<versión>_<arquitectura>.deb
```

Los scripts usan `jpackage` (sin plugins de Maven ni `module-info.java`), ejecutan `mvn clean verify` antes de empaquetar y dejan todo en `target/jpackage/`. No instalar paquetes ni usar `sudo` desde un agente; la instalación la realiza el usuario. Si cambia la clase principal, revisar `StartupWMClass` (se deriva de ella en `build-deb.sh`) y verificar el `WM_CLASS` real con `xprop`. El empaquetado no debe modificar la configuración de los usuarios.

Integración continua y versiones (solicitadas por el usuario después del MVP): `.github/workflows/ci.yml` ejecuta `mvn --batch-mode --no-transfer-progress clean verify` en cada push y pull request; `.github/workflows/release.yml` publica una versión en GitHub Releases al empujar una etiqueta `v<MAJOR>.<MINOR>.<PATCH>`. Para simular una versión sin publicar:

```bash
packaging/release/build-release-assets.sh                     # dist/: .deb, .tar.gz, JAR y SHA256SUMS
packaging/release/validate-release-version.sh v0.2.0 "$(packaging/release/project-version.sh)"
```

La versión de `pom.xml` es la única fuente de versión (`X.Y.Z-SNAPSHOT` entre versiones). La versión 0.1.0, primera versión pública con el MVP completo, se publicó el 2026-12-14 (etiqueta `v0.1.0`); la versión de desarrollo actual es `0.2.0-SNAPSHOT`. Las versiones publicadas y sus etiquetas no se modifican. Un agente no crea ni empuja etiquetas, no publica versiones, no cambia la versión del POM ni la de `CHANGELOG.md` salvo instrucción explícita, y no añade permisos de escritura fuera del job `publish`. Mantener las acciones fijadas por SHA de commit con su versión en un comentario. Registrar los cambios relevantes en la sección `Unreleased` de `CHANGELOG.md`.

Las notas de versión (`packaging/release/release-notes.sh`) toman los cambios de `CHANGELOG.md`: para una versión SNAPSHOT, de la entrada de su versión o de `Unreleased`, y si ninguna documenta cambios generan `No changes documented yet. This is a development build.`; una versión estable sin cambios en su propia entrada debe seguir fallando. Al modificar el script, ejecutar `packaging/release/test-release-notes.sh` (solo Bash; CI lo ejecuta dentro del job `Build and test (JDK 25)`) y ampliar sus casos si cambia el comportamiento.

Dependabot (`.github/dependabot.yml`) actualiza únicamente las GitHub Actions, cada lunes, y conserva la fijación por SHA. No añadir actualizaciones de Maven ni fusión automática sin autorización; sus pull requests se revisan como cualquier otro cambio. Si se renombra el job de CI, actualizar también el check obligatorio de la protección de `main`.

La protección de `main` es una configuración de GitHub, no del repositorio. La recomendada: pull request obligatorio con conversaciones resueltas, check `Build and test (JDK 25)` obligatorio con la rama actualizada y sin force push ni borrado (ver `README.md`). Un agente no la modifica y no afirma que esté configurada sin consultarla (por ejemplo, `gh api repos/LRSegura/Hybrid-Work-Calendar/rulesets`).

No afirmar que las pruebas pasan, que la aplicación compila o que la interfaz fue verificada sin haber ejecutado las comprobaciones correspondientes. Si el entorno es headless, no intentar ocultar esa limitación: ejecutar las pruebas puras de dominio e indicar qué validaciones visuales quedan pendientes.

## 10. Flujo de trabajo para agentes

Antes de implementar:

1. Leer `AGENTS.md`, `SPECIFICATION.md` y la documentación existente.
2. Inspeccionar la estructura del repositorio, sus archivos de construcción y el estado de Git (si aplica).
3. Identificar qué requisitos se encuentran pendientes y cuáles afectan la tarea solicitada.
4. Proponer o seguir un plan acotado al cambio solicitado; no reescribir el proyecto por defecto.

Durante la implementación:

1. Implementar y probar primero la lógica de dominio cuando la tarea la afecte.
2. Mantener cambios pequeños, coherentes y compilables.
3. Integrar la interfaz a través de contratos de dominio, sin duplicar su comportamiento.
4. Ejecutar las comprobaciones disponibles y corregir regresiones introducidas por el cambio.
5. Actualizar la documentación si cambia el comportamiento, la estructura o los comandos de ejecución.

Al finalizar, comunicar:

- Qué se implementó o modificó y qué requisitos satisface.
- Qué archivos relevantes se crearon o modificaron.
- Qué comandos y pruebas se ejecutaron y sus resultados reales.
- Qué verificaciones no pudieron realizarse, errores pendientes o supuestos relevantes.

No revertir cambios preexistentes del usuario, ni eliminar archivos ajenos a la tarea. No realizar commits, push, publicación, cambios de licencia ni operaciones destructivas de Git sin una instrucción explícita. No incorporar secretos, credenciales ni datos personales al repositorio.

## 11. Control del alcance

El MVP no incluye:

- Bases de datos, historial de ciclos, sincronización ni cuentas de usuario. La persistencia local de RF-08 sí forma parte del MVP.
- Integración con otros calendarios, servicios externos o APIs.
- Feriados, vacaciones, excepciones y cambios históricos de horario.
- Vista anual, exportaciones, notificaciones, temas adicionales o personalizables, detección del tema del sistema, ventana de preferencias ni instaladores nativos (salvo el paquete Debian para Linux y su publicación en GitHub Releases, solicitados después del MVP). Los temas claro y oscuro (RF-09) y la persistencia del tema elegido (RF-10) sí están incluidos por solicitud del usuario.

No implementar mejoras futuras solo porque aparecen en `SPECIFICATION.md`. Su inclusión requiere una nueva solicitud del usuario.

## 12. Definition of Done

Una tarea puede considerarse terminada cuando cumple los requisitos aplicables, respeta el alcance y las convenciones de este archivo, mantiene la separación entre Swing y el dominio, y cuenta con las pruebas o verificaciones pertinentes. Para considerar terminado todo el MVP, revisar además la lista de criterios de aceptación de `SPECIFICATION.md`.

Si una verificación no puede ejecutarse, indicar el motivo y el riesgo residual. No presentar trabajo parcialmente comprobado como si estuviera completamente validado.
