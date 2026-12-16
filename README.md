# Kaiju — Inventario (EFT DSY1105)

**Asignatura:** Desarrollo de Aplicaciones Móviles (`DSY1105` — Sección `002D`) | **Evaluación:** Examen Final Transversal (EFT) | **Equipo:** 10 | **Docente:** Michael Catalán

Aplicación Android para la gestión y trazabilidad de inventario de Kaiju (tienda de ropa): control de stock, registro de movimientos, alertas de stock bajo y ranking de ventas, según el perfil de cada usuario. Los usuarios y sus perfiles se gestionan en un backend propio, al que la app se conecta con Retrofit.

### Enlaces del proyecto y entregables EFT

- **Repositorio del backend:** **https://github.com/sebastiantf1-gh/kaiju-inventario-app-backend**
- **Documentación del proyecto (Google Drive):** **https://drive.google.com/drive/folders/13s2WA4ZzId82Q_gFcIXx0CrANyvlLMMP?usp=drive_link**
- **Video de presentación EFT (MP4 directo):** **https://drive.google.com/file/d/1JODNZN049eIHizYna6PyX7TaiXvqOpwD/view?usp=drive_link**
- **Tablero de planificación (Trello):** **https://trello.com/b/aqed8e5i/kaiju-app**

## Integrantes

| Nombre completo | Correo |
| --- | --- |
| Benjamin Vasquez | benjam.vasquezc@duocuc.cl |
| Camilo Vera | c.vera2@duocuc.cl |
| Sebastian Toro | se.torof@duocuc.cl |

## Funcionalidades

- **Inicio de sesión contra el backend** (RF-01): el usuario ingresa correo y contraseña, el backend responde con un token JWT y el rol. La app muestra solo lo que corresponde a cada perfil.
- **Gestión de usuarios** (solo Administrador): listar, crear, editar y eliminar usuarios, con Retrofit hacia el backend. Los cambios persisten en la base de datos del backend.
- **Catálogo** (RF-02, RF-03): productos con nombre, categoría, precio y cantidad; búsqueda por nombre o código y filtro por categoría. Los productos con stock bajo aparecen marcados.
- **Detalle de producto** (RF-04): datos, nivel de stock e historial de movimientos, del más reciente al más antiguo.
- **Crear y editar productos** (RF-05, solo Administrador): formulario validado (código obligatorio y único, nombre de al menos 3 caracteres, precio mayor que cero, stock mínimo mayor o igual a cero).
- **Registro de movimientos** (RF-06, RF-07, RF-08): entradas, salidas por venta, salidas por consumo y ajustes, con actualización automática del stock.
- **Historial de movimientos** (solo Administrador): bitácora completa. Un movimiento no se edita ni se borra.
- **Alertas** (RF-09): productos con `stockActual <= stockMinimo` (Administrador y Encargado de Inventario). Al tocar uno se abre su detalle.
- **Ranking de ventas**: más y menos vendidos, resumen consolidado y tendencias por categoría.
- **Persistencia local con Room** (RF-10): productos y movimientos se conservan al cerrar y volver a abrir la app.
- **API externa (PokéAPI)**: pantalla Pokédex que consume una API pública con Retrofit, separada del backend (ver más abajo).

## Perfiles y permisos

| Perfil | Qué puede hacer |
| --- | --- |
| `ADMINISTRADOR` | Gestionar usuarios, crear y editar productos, ver historial, catálogo, detalle y alertas. Movimientos: `ENTRADA` y `AJUSTE`. |
| `ENCARGADO_INVENTARIO` | Ver catálogo, detalle y alertas. Movimientos: `ENTRADA`, `SALIDA_VENTA`, `SALIDA_CONSUMO` y `AJUSTE`. |
| `VENDEDOR` | Ver catálogo y detalle. Movimientos: solo `SALIDA_VENTA`. |

El rol viene del backend (`Rol.desdeBackend`): `Administrador` → administrador, `Encargado de inventario` → encargado de inventario, cualquier otro valor → vendedor. Cada perfil resuelve sus permisos y movimientos habilitados mediante polimorfismo en `Rol`, y la barra inferior se adapta automáticamente al rol autenticado.

## Reglas de negocio

- **RN-01**: una salida no puede dejar el stock bajo cero. Se valida en el formulario y de nuevo en el repositorio.
- **RN-02**: el precio es mayor que cero y el stock mínimo es mayor o igual a cero.
- **RN-03**: el código del producto es obligatorio y no se repite.
- **RN-04**: todo ajuste de inventario exige un motivo.
- **RN-05**: cada movimiento guarda fecha, tipo, cantidad y quién lo registró; no se edita ni se borra.
- **RN-06**: un producto está en alerta cuando su cantidad disponible es igual o menor a su stock mínimo.

## Recursos nativos

- **Cámara (lector de códigos)**: escaneo de QR y códigos de barras con **ML Kit Barcode Scanning**, con flujo completo de permisos en tiempo de ejecución (solicitud, explicación con diálogo y verificación al volver de Ajustes con `LifecycleResumeEffect`). Si el usuario rechaza el permiso, puede ingresar el código a mano.
- **Galería**: selector de foto de referencia con `PickVisualMedia` (sin permisos de almacenamiento). La imagen se guarda en Room y se muestra con **Coil 3**.
- **Compartir**: envío de reportes de stock y ventas a otras apps con `Intent.ACTION_SEND`, con confirmación háptica.

## Backend de usuarios y endpoints

Repositorio del backend: **https://github.com/sebastiantf1-gh/kaiju-inventario-app-backend**

El backend (Java 21 + Spring Boot, autenticación con JWT) corre con el prefijo `/api`. La app lo consume con Retrofit (`KaijuApiService`). Endpoints usados:

| Método | Ruta | Uso en la app |
| --- | --- | --- |
| `POST` | `/api/v1/auth/login` | Iniciar sesión (devuelve token y usuario con su rol) |
| `GET` | `/api/v1/usuarios` | Listar usuarios |
| `POST` | `/api/v1/usuarios` | Crear usuario |
| `PUT` | `/api/v1/usuarios/{id}` | Editar usuario |
| `DELETE` | `/api/v1/usuarios/{id}` | Eliminar usuario |

Todas las rutas, salvo el login, envían el token en el encabezado `Authorization: Bearer <token>`.

**Dónde viven los datos:** usuarios y perfiles en la base de datos del backend; productos y movimientos en el teléfono (Room).

## API externa: Pokédex (PokéAPI)

**API:** PokéAPI (https://pokeapi.co)  
**Endpoint:** `GET https://pokeapi.co/api/v2/pokemon/{nombre}`

Es una API distinta del backend: solo se muestra, no se guarda y no toca los productos ni los usuarios.

**Cómo acceder:** en la pantalla de Login, tocar 5 veces seguidas el título de la barra superior.

**Cómo probarla:**
- Consulta exitosa: buscar `pikachu` o un número entre 1 y 25.
- Entrada inválida: dejar el campo vacío y presionar Buscar, o buscar un nombre que no existe.
- Falla de conexión: activar modo avión, buscar un Pokémon no consultado antes, reactivar internet y presionar Reintentar.

## Pruebas y cobertura

**Pruebas unitarias** (**105 pruebas aprobadas** en 7 suites dentro de `app/src/test`, con Kotest + MockK + `coroutines-test`):

- `InventarioRepositorySpec`: reglas de stock `RN-01`, `RN-05` y `RN-06`, entradas, ajustes, transacciones atómicas, precarga inicial y manejo de errores de base de datos.
- `InventarioViewModelSpec`: validaciones de formulario de productos (`RN-02`, `RN-03`) y movimientos (`RN-04`, cantidades inválidas), edición, actualización de imagen y recorrido completo contra el repositorio.
- `SesionViewModelSpec`: autenticación contra backend (`200`, `401`, errores de red), asignación de rol desde el servidor, permisos por perfil y cierre de sesión.
- `UsuariosViewModelSpec`: CRUD completo de usuarios contra la API, validaciones locales de campos y manejo de errores HTTP (`400`, `401`, `403`, `404`, `409` por correo duplicado o intento de autoeliminación).
- `PokemonRepositorySpec`: normalización de consultas, caché en memoria por nombre y número, y propagación de errores de red sin contaminar la caché.
- `PokedexViewModelSpec`: validación de consulta vacía, prevención de solicitudes simultáneas, respuesta exitosa y manejo de errores `404`, `5xx`, `IOException`, `JsonParseException` y cancelación de corrutinas.
- `RolConvertersSpec`: mapeo de roles desde backend (`Rol.desdeBackend`), verificación polimórfica de permisos/movimientos por perfil y conversión bidireccional de `TipoMovimiento` en Room (`Converters`).

**Cobertura real del código lógico** (ejecutada sobre `app/src/test` con Android Studio Coverage):

| Paquete | Cobertura de líneas | Cobertura de ramas |
| --- | :---: | :---: |
| `repository` | **100%** (223 / 223) | **100%** (12 / 12) |
| `viewmodel` | **96%** (347 / 360) | **89%** (140 / 157) |
| `model` | **90%** (108 / 119) | **87%** (7 / 8) |
| **Subtotal lógica pura (`repository` + `viewmodel` + `model`)** | **96,6%** (678 / 702) | **90,9%** |
| **Total lógico incluyendo `Converters` (100%) y `remote`** | **92,9%** (684 / 736) | — |

*(El detalle completo de casos, capturas de ejecución y reporte HTML se encuentra en `DSY1105_002D_Equipo10_Informe_Testing.pdf` dentro de la carpeta Drive del equipo).*

**Pruebas de emulación** (2 pruebas en `app/src/androidTest`, Compose UI Test): `LoginPantallaTest` abre la app y comprueba las validaciones del login en pantalla (campos vacíos y formato de correo sin `@`).

Cómo ejecutarlas:
- Unitarias: clic derecho sobre `com.example.kaiju (test)` → **Run** (o **Run with Coverage**), o mediante terminal con `./gradlew testDebugUnitTest`.
- Emulación: con un emulador abierto, clic derecho sobre `com.example.kaiju (androidTest)` → **Run**.

## APK firmado

El APK firmado en modo release está en [`app/release/app-release.apk`](app/release/app-release.apk). La firma se configura en `app/build.gradle.kts` (`signingConfigs`), que lee las credenciales desde `keystore.properties` (excluido del repositorio). La llave académica del curso está en [`llaves/practica-curso.jks`](llaves/practica-curso.jks) (alias `practica`).

Para generarlo:

1. Ir a **Build → Generate Signed Bundle / APK...** y seleccionar **APK**.
2. Seleccionar la llave `llaves/practica-curso.jks` e ingresar sus credenciales.
3. Elegir la variante **release** y finalizar. El APK firmado se genera en `app/release/`.

Contenido de la carpeta `llaves/`:

```
PS> Get-ChildItem llaves
practica-curso.jks
```

Verificación de la firma de `app/release/app-release.apk`:

```
PS> apksigner verify --print-certs app\release\app-release.apk
Signer #1 certificate DN: L=Buin, OU=Duoc, CN=Benjamin Vasquez
Signer #1 certificate SHA-256 digest: 6fcdc1495625c9fe65113705ad1ed98f82546e95601ef8af6aa09c0adefa920e
Signer #1 certificate SHA-1 digest: 20b8859e95fda3080f7a8ebabe4f6b480603ed9b
```

**Capturas:**

<img width="822" height="188" alt="apksigner (2)" src="https://github.com/user-attachments/assets/d4cc0346-aed3-4416-9e76-83ed4260049d" />
<img width="523" height="223" alt="capturasllaves" src="https://github.com/user-attachments/assets/2c370a3f-9224-4e13-ae2c-80599becb9a1" />

> La llave es solo de práctica, creada exclusivamente para este curso. No se usa en ninguna app real.

## Tecnologías

- Kotlin y Jetpack Compose (Material 3), Navigation Compose
- Arquitectura MVVM con `StateFlow` y contratos por interfaz (`RepositorioInventario`, `RepositorioPokemon`)
- Room 2.8.4 con KSP (persistencia local y migración explícita `MIGRATION_1_2`)
- Retrofit 3 + Gson (backend y PokéAPI), Coil 3 (imágenes), ML Kit (escáner)
- Android Gradle Plugin 9.4.1, Kotlin 2.2.10, Gradle 9.6.0
- `minSdk` 24, `targetSdk` / `compileSdk` 37

## Estructura del proyecto

```
kaiju-inventario-app-main/
├─ app/
│  ├─ release/
│  │  ├─ app-release.apk
│  │  └─ output-metadata.json
│  ├─ src/
│  │  ├─ androidTest/
│  │  │  └─ java/
│  │  │     └─ com/
│  │  │        └─ example/
│  │  │           └─ kaiju/
│  │  │              └─ LoginPantallaTest.kt
│  │  ├─ main/
│  │  │  ├─ java/
│  │  │  │  └─ com/
│  │  │  │     └─ example/
│  │  │  │        └─ kaiju/
│  │  │  │           ├─ database/
│  │  │  │           │  ├─ Converters.kt
│  │  │  │           │  ├─ KaijuDatabase.kt
│  │  │  │           │  ├─ MovimientoDao.kt
│  │  │  │           │  └─ ProductoDao.kt
│  │  │  │           ├─ model/
│  │  │  │           │  ├─ AuthResponse.kt
│  │  │  │           │  ├─ ErroresLogin.kt
│  │  │  │           │  ├─ FormularioLoginEstado.kt
│  │  │  │           │  ├─ FormularioMovimientoEstado.kt
│  │  │  │           │  ├─ FormularioProductoEstado.kt
│  │  │  │           │  ├─ LoginRequest.kt
│  │  │  │           │  ├─ Movimiento.kt
│  │  │  │           │  ├─ PokemonDto.kt
│  │  │  │           │  ├─ Producto.kt
│  │  │  │           │  ├─ Rol.kt
│  │  │  │           │  ├─ TipoMovimiento.kt
│  │  │  │           │  ├─ Usuario.kt
│  │  │  │           │  ├─ UsuarioCreateRequest.kt
│  │  │  │           │  ├─ UsuarioResponse.kt
│  │  │  │           │  └─ UsuarioUpdateRequest.kt
│  │  │  │           ├─ navigation/
│  │  │  │           │  ├─ AppNavHost.kt
│  │  │  │           │  └─ Rutas.kt
│  │  │  │           ├─ remote/
│  │  │  │           │  ├─ KaijuApiClient.kt
│  │  │  │           │  ├─ KaijuApiService.kt
│  │  │  │           │  ├─ PokeApi.kt
│  │  │  │           │  └─ PokeApiClient.kt
│  │  │  │           ├─ repository/
│  │  │  │           │  ├─ DatosDePrueba.kt
│  │  │  │           │  ├─ InventarioRepository.kt
│  │  │  │           │  ├─ PokemonRepository.kt
│  │  │  │           │  ├─ RepositorioInventario.kt
│  │  │  │           │  └─ RepositorioPokemon.kt
│  │  │  │           ├─ ui/
│  │  │  │           │  ├─ components/
│  │  │  │           │  │  ├─ BarraSuperior.kt
│  │  │  │           │  │  ├─ BotonCerrarSesion.kt
│  │  │  │           │  │  ├─ BotonConPermisoCamara.kt
│  │  │  │           │  │  ├─ BotonFlotanteAgregar.kt
│  │  │  │           │  │  ├─ BotonMarcar.kt
│  │  │  │           │  │  ├─ IndicadorStock.kt
│  │  │  │           │  │  ├─ ListaProductos.kt
│  │  │  │           │  │  ├─ RecursosNativosKaiju.kt
│  │  │  │           │  │  ├─ TarjetaMovimientos.kt
│  │  │  │           │  │  ├─ TarjetaProducto.kt
│  │  │  │           │  │  └─ TarjetaProductoAlerta.kt
│  │  │  │           │  ├─ screen/
│  │  │  │           │  │  ├─ PantallaAlertas.kt
│  │  │  │           │  │  ├─ PantallaCatalogo.kt
│  │  │  │           │  │  ├─ PantallaDetalleProducto.kt
│  │  │  │           │  │  ├─ PantallaFormularioProducto.kt
│  │  │  │           │  │  ├─ PantallaHistorialMovimientos.kt
│  │  │  │           │  │  ├─ PantallaLogin.kt
│  │  │  │           │  │  ├─ PantallaMovimiento.kt
│  │  │  │           │  │  ├─ PantallaPokedex.kt
│  │  │  │           │  │  ├─ PantallaRanking.kt
│  │  │  │           │  │  └─ PantallaUsuarios.kt
│  │  │  │           │  └─ theme/
│  │  │  │           │     ├─ Color.kt
│  │  │  │           │     ├─ Theme.kt
│  │  │  │           │     └─ Type.kt
│  │  │  │           ├─ viewmodel/
│  │  │  │           │  ├─ InventarioViewModel.kt
│  │  │  │           │  ├─ InventarioViewModelFactory.kt
│  │  │  │           │  ├─ PokedexUiState.kt
│  │  │  │           │  ├─ PokedexViewModel.kt
│  │  │  │           │  ├─ PokedexViewModelFactory.kt
│  │  │  │           │  ├─ SesionViewModel.kt
│  │  │  │           │  ├─ UsuarioUiState.kt
│  │  │  │           │  └─ UsuarioViewModel.kt
│  │  │  │           └─ MainActivity.kt
│  │  │  ├─ keepRules/
│  │  │  │  └─ rules.keep
│  │  │  ├─ res/
│  │  │  │  ├─ drawable/
│  │  │  │  │  ├─ ic_launcher_background.xml
│  │  │  │  │  └─ ic_launcher_foreground.xml
│  │  │  │  ├─ mipmap-anydpi-v26/
│  │  │  │  │  ├─ ic_launcher_round.xml
│  │  │  │  │  └─ ic_launcher.xml
│  │  │  │  ├─ mipmap-hdpi/
│  │  │  │  │  ├─ ic_launcher_foreground.webp
│  │  │  │  │  ├─ ic_launcher_round.webp
│  │  │  │  │  └─ ic_launcher.webp
│  │  │  │  ├─ mipmap-mdpi/
│  │  │  │  │  ├─ ic_launcher_foreground.webp
│  │  │  │  │  ├─ ic_launcher_round.webp
│  │  │  │  │  └─ ic_launcher.webp
│  │  │  │  ├─ mipmap-xhdpi/
│  │  │  │  │  ├─ ic_launcher_foreground.webp
│  │  │  │  │  ├─ ic_launcher_round.webp
│  │  │  │  │  └─ ic_launcher.webp
│  │  │  │  ├─ mipmap-xxhdpi/
│  │  │  │  │  ├─ ic_launcher_foreground.webp
│  │  │  │  │  ├─ ic_launcher_round.webp
│  │  │  │  │  └─ ic_launcher.webp
│  │  │  │  ├─ mipmap-xxxhdpi/
│  │  │  │  │  ├─ ic_launcher_foreground.webp
│  │  │  │  │  ├─ ic_launcher_round.webp
│  │  │  │  │  └─ ic_launcher.webp
│  │  │  │  ├─ values/
│  │  │  │  │  ├─ colors.xml
│  │  │  │  │  ├─ ic_launcher_background.xml
│  │  │  │  │  ├─ strings.xml
│  │  │  │  │  └─ themes.xml
│  │  │  │  └─ xml/
│  │  │  │     ├─ backup_rules.xml
│  │  │  │     └─ data_extraction_rules.xml
│  │  │  ├─ AndroidManifest.xml
│  │  │  └─ ic_launcher-playstore.png
│  │  └─ test/
│  │     └─ java/
│  │        └─ com/
│  │           └─ example/
│  │              └─ kaiju/
│  │                 ├─ InventarioRespositorySpec.kt
│  │                 ├─ InventarioViewModelSpec.kt
│  │                 ├─ PokedexViewModelSpec.kt
│  │                 ├─ PokemonRepositorySpec.kt
│  │                 ├─ RolConvertersSpec.kt
│  │                 ├─ SesionViewModelSpec.kt
│  │                 └─ UsuariosViewModelSpec.kt
│  ├─ .gitignore
│  └─ build.gradle.kts
├─ gradle/
│  ├─ wrapper/
│  │  ├─ gradle-wrapper.jar
│  │  └─ gradle-wrapper.properties
│  ├─ gradle-daemon-jvm.properties
│  └─ libs.versions.toml
├─ llaves/
│  └─ practica-curso.jks
├─ .gitignore
├─ build.gradle.kts
├─ gradle.properties
├─ gradlew
├─ gradlew.bat
├─ README.md
└─ settings.gradle.kts

```

## Cómo ejecutar el proyecto

**Requisitos:** Android Studio compatible con AGP 9.4.1 (JDK 11 o superior) y un emulador o teléfono con Android 7.0 (API 24) o superior.

1. **Clonar el repositorio de la app**, abrirlo en Android Studio y esperar la sincronización de Gradle.
2. **Levantar el backend de usuarios** (repositorio enlazado arriba; su README explica cómo ejecutarlo). La app necesita un usuario existente en el backend para iniciar sesión.
3. **Apuntar la app al backend.** La URL base está configurada en `BASE_URL`, en `app/src/main/java/com/example/kaiju/remote/KaijuApiClient.kt`:
    - Backend en **AWS EC2 (Elastic IP principal)**: `http://34.232.163.85:8080/api/`
    - Backend en el **mismo computador** que el emulador: `http://10.0.2.2:8080/api/`
4. Presionar Run ▶ en un emulador o teléfono (o instalar `app/release/app-release.apk`).
5. Ingresar con un usuario del backend.

La primera ejecución crea la base de datos local `kaiju_database` y la precarga con productos de prueba. Para reiniciarla, desinstalar la app o borrar sus datos desde Ajustes.

## Decisiones propias del equipo

- **Login contra el backend** con JWT, en lugar del login de demostración de la primera versión.
- **POO explícita en dominio y datos**: se definieron las interfaces `RepositorioInventario` y `RepositorioPokemon` para desacoplar ViewModels de sus implementaciones, además de métodos polimórficos en `Rol` para encapsular permisos y movimientos habilitados por perfil.
- **ML Kit** para el escaneo real de códigos, con degradación elegante: si se rechaza el permiso de cámara, se permite el ingreso manual del código.
- **Persistencia local con migración explícita (`MIGRATION_1_2`)** en Room para actualizar la base de datos a la versión 2 (soporte de `detalle` e `imagenUri` desde galería) preservando los productos y movimientos existentes sin borrar datos del usuario.
- **Productos y movimientos locales, usuarios remotos**: el inventario funciona sin conexión; solo el login y la gestión de usuarios dependen del backend.
- **Reutilización y adaptación del backend**: se tomó como base un servicio Spring Boot previo del equipo (*Sonido Vivo*), clonándolo en un repositorio independiente (`kaiju-inventario-app-backend`) y desplegándolo en una carpeta separada dentro de la misma instancia AWS EC2 para adaptarlo a los roles y usuarios de Kaiju.

## Limitaciones conocidas

- Las imágenes de la galería dependen de la persistencia de permisos locales (`takePersistableUriPermission`): podrían dejar de mostrarse si el usuario mueve o borra la foto original.
- Sin conexión con el backend no se puede iniciar sesión ni gestionar usuarios.

## Enlaces

- **Tablero de Trello:** **https://trello.com/b/aqed8e5i/kaiju-app**
- **Repositorio del backend:** **https://github.com/sebastiantf1-gh/kaiju-inventario-app-backend**
- **Documentación API (Swagger UI en AWS EC2):** **http://34.232.163.85:8080/api/swagger-ui/index.html#/**
- **Documentación del proyecto (Google Drive):** **https://drive.google.com/drive/folders/13s2WA4ZzId82Q_gFcIXx0CrANyvlLMMP?usp=drive_link**
- **Video de presentación EFT (MP4 directo):** **https://drive.google.com/file/d/1JODNZN049eIHizYna6PyX7TaiXvqOpwD/view?usp=drive_link**