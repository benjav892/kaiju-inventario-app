package com.example.kaiju

import com.example.kaiju.model.UsuarioCreateRequest
import com.example.kaiju.model.UsuarioResponse
import com.example.kaiju.model.UsuarioUpdateRequest
import com.example.kaiju.remote.KaijuApiService
import com.example.kaiju.viewmodel.UsuariosViewModel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class UsuariosViewModelSpec : FunSpec({

    val dispatcher = StandardTestDispatcher()
    beforeTest { Dispatchers.setMain(dispatcher) }
    afterTest { Dispatchers.resetMain() }

    test("cargarUsuarios obtiene la lista desde la API y actualiza el estado") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val usuariosMock = listOf(
                UsuarioResponse(1, "Admin", "Kaiju", "admin@duoc.cl", "+56911111111", "Administrador"),
                UsuarioResponse(2, "Ana", "Pérez", "ana@duoc.cl", null, "Vendedor")
            )
            coEvery { api.listarUsuarios() } returns usuariosMock
            val vm = UsuariosViewModel(api)

            vm.cargarUsuarios()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe null
            vm.uiState.value.usuarios.size shouldBe 2
            vm.uiState.value.usuarios[1].rol shouldBe "Vendedor"
        }
    }

    test("cargarUsuarios muestra error HTTP cuando el servidor falla") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error500 = HttpException(Response.error<List<UsuarioResponse>>(500, "".toResponseBody(null)))
            coEvery { api.listarUsuarios() } throws error500
            val vm = UsuariosViewModel(api)

            vm.cargarUsuarios()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "Error al cargar usuarios (500)"
        }
    }

    test("cargarUsuarios muestra sin conexión ante IOException") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.listarUsuarios() } throws IOException("sin red")
            val vm = UsuariosViewModel(api)

            vm.cargarUsuarios()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "Sin conexión con el servidor"
        }
    }

    test("guardarUsuario rechaza nombre o apellido vacío sin llamar al backend") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val vm = UsuariosViewModel(api)
            vm.abrirFormularioCrear()
            vm.onNombreChange("")
            vm.onApellidoChange("Rojas")
            vm.onEmailChange("nuevo@duoc.cl")
            vm.onPasswordChange("123456")

            vm.guardarUsuario()

            vm.uiState.value.errorFormulario shouldBe "Nombre y apellido son obligatorios"
            coVerify(exactly = 0) { api.crearUsuario(any()) }
        }
    }

    test("guardarUsuario rechaza correo inválido y contraseña corta al crear sin llamar al backend") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val vm = UsuariosViewModel(api)
            vm.abrirFormularioCrear()
            vm.onNombreChange("Carlos")
            vm.onApellidoChange("López")
            vm.onEmailChange("correo-invalido")
            vm.onPasswordChange("123456")

            vm.guardarUsuario()
            vm.uiState.value.errorFormulario shouldBe "Ingresa un correo válido (@duoc.cl o @gmail.com)"

            vm.onEmailChange("carlos@duoc.cl")
            vm.onPasswordChange("123")
            vm.guardarUsuario()
            vm.uiState.value.errorFormulario shouldBe "La contraseña debe tener al menos 4 caracteres"

            coVerify(exactly = 0) { api.crearUsuario(any()) }
        }
    }

    test("guardarUsuario crea un usuario correctamente, cierra el formulario y recarga la lista") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val creado = UsuarioResponse(3, "Carlos", "López", "carlos@duoc.cl", null, "Vendedor")
            coEvery { api.crearUsuario(any()) } returns creado
            coEvery { api.listarUsuarios() } returns listOf(creado)
            val vm = UsuariosViewModel(api)

            vm.abrirFormularioCrear()
            vm.onNombreChange("  Carlos ")
            vm.onApellidoChange(" López  ")
            vm.onEmailChange("  CARLOS@DUOC.CL ")
            vm.onPasswordChange("123456")
            vm.onTelefonoChange("   ")
            vm.onRolChange("Vendedor")

            vm.guardarUsuario()
            advanceUntilIdle()

            coVerify(exactly = 1) {
                api.crearUsuario(
                    UsuarioCreateRequest(
                        nombre = "Carlos",
                        apellido = "López",
                        email = "carlos@duoc.cl",
                        password = "123456",
                        numeroTelefono = null,
                        rol = "Vendedor"
                    )
                )
            }
            vm.uiState.value.mostrarFormulario shouldBe false
            vm.uiState.value.mensajeExito shouldBe "Usuario creado correctamente"
            vm.uiState.value.usuarios shouldBe listOf(creado)
        }
    }

    test("guardarUsuario edita datos y rol de un usuario existente y recarga la lista") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val original = UsuarioResponse(2, "Ana", "Pérez", "ana@duoc.cl", null, "Vendedor")
            val actualizado = UsuarioResponse(2, "Ana María", "Pérez", "ana@duoc.cl", "+56999999999", "Encargado de inventario")
            coEvery { api.actualizarUsuario(2L, any()) } returns actualizado
            coEvery { api.listarUsuarios() } returns listOf(actualizado)
            val vm = UsuariosViewModel(api)

            vm.abrirFormularioEditar(original)
            vm.onNombreChange("Ana María")
            vm.onTelefonoChange("+56999999999")
            vm.onRolChange("Encargado de inventario")

            vm.guardarUsuario()
            advanceUntilIdle()

            coVerify(exactly = 1) {
                api.actualizarUsuario(
                    id = 2L,
                    request = UsuarioUpdateRequest(
                        nombre = "Ana María",
                        apellido = "Pérez",
                        numeroTelefono = "+56999999999",
                        rol = "Encargado de inventario"
                    )
                )
            }
            vm.uiState.value.mostrarFormulario shouldBe false
            vm.uiState.value.usuarioEditando shouldBe null
            vm.uiState.value.mensajeExito shouldBe "Usuario actualizado correctamente"
            vm.uiState.value.usuarios shouldBe listOf(actualizado)
        }
    }

    test("abrirFormularioEditar usa Vendedor si el rol no está disponible y cerrarFormulario limpia el estado") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val cliente = UsuarioResponse(4, "Sofía", "Díaz", "sofia@gmail.com", "+56933333333", "Cliente")
            val vm = UsuariosViewModel(api)

            vm.abrirFormularioEditar(cliente)
            vm.uiState.value.mostrarFormulario shouldBe true
            vm.uiState.value.rolSeleccionado shouldBe "Vendedor"
            vm.uiState.value.numeroTelefono shouldBe "+56933333333"

            vm.cerrarFormulario()
            vm.uiState.value.mostrarFormulario shouldBe false
            vm.uiState.value.usuarioEditando shouldBe null
            vm.uiState.value.errorFormulario shouldBe null
        }
    }

    test("guardarUsuario muestra error 409 cuando el correo ya está registrado") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error409 = HttpException(Response.error<UsuarioResponse>(409, "".toResponseBody(null)))
            coEvery { api.crearUsuario(any()) } throws error409
            val vm = UsuariosViewModel(api)
            vm.abrirFormularioCrear()
            vm.onNombreChange("Carlos")
            vm.onApellidoChange("López")
            vm.onEmailChange("admin@duoc.cl")
            vm.onPasswordChange("123456")

            vm.guardarUsuario()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.errorFormulario shouldBe "Ese correo ya está registrado"
        }
    }

    test("guardarUsuario muestra error 400 ante datos inválidos en el servidor") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error400 = HttpException(Response.error<UsuarioResponse>(400, "".toResponseBody(null)))
            coEvery { api.crearUsuario(any()) } throws error400
            val vm = UsuariosViewModel(api)
            vm.abrirFormularioCrear()
            vm.onNombreChange("Carlos")
            vm.onApellidoChange("López")
            vm.onEmailChange("carlos@otro.com")
            vm.onPasswordChange("123456")

            vm.guardarUsuario()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.errorFormulario shouldBe "Datos inválidos (revisa dominio del correo o rol en el servidor)"
        }
    }

    test("guardarUsuario muestra error 403 cuando faltan permisos de Administrador") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error403 = HttpException(Response.error<UsuarioResponse>(403, "".toResponseBody(null)))
            coEvery { api.crearUsuario(any()) } throws error403
            val vm = UsuariosViewModel(api)
            vm.abrirFormularioCrear()
            vm.onNombreChange("Carlos")
            vm.onApellidoChange("López")
            vm.onEmailChange("carlos@duoc.cl")
            vm.onPasswordChange("123456")

            vm.guardarUsuario()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.errorFormulario shouldBe "No tienes permisos de Administrador"
        }
    }

    test("guardarUsuario muestra error genérico ante otro código HTTP como 500") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error500 = HttpException(Response.error<UsuarioResponse>(500, "".toResponseBody(null)))
            coEvery { api.crearUsuario(any()) } throws error500
            val vm = UsuariosViewModel(api)
            vm.abrirFormularioCrear()
            vm.onNombreChange("Carlos")
            vm.onApellidoChange("López")
            vm.onEmailChange("carlos@duoc.cl")
            vm.onPasswordChange("123456")

            vm.guardarUsuario()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.errorFormulario shouldBe "Error del servidor (500)"
        }
    }

    test("guardarUsuario muestra error de red ante IOException") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.crearUsuario(any()) } throws IOException("timeout")
            val vm = UsuariosViewModel(api)
            vm.abrirFormularioCrear()
            vm.onNombreChange("Carlos")
            vm.onApellidoChange("López")
            vm.onEmailChange("carlos@duoc.cl")
            vm.onPasswordChange("123456")

            vm.guardarUsuario()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.errorFormulario shouldBe "Error de red con el servidor"
        }
    }

    test("eliminarUsuario elimina correctamente y recarga la lista") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.eliminarUsuario(2L) } returns Response.success(null)
            coEvery { api.listarUsuarios() } returns emptyList()
            val vm = UsuariosViewModel(api)

            vm.eliminarUsuario(2L)
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe null
            vm.uiState.value.mensajeExito shouldBe "Usuario eliminado"
            vm.uiState.value.usuarios shouldBe emptyList()
        }
    }

    test("eliminarUsuario muestra error 409 al intentar borrar la propia cuenta activa") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.eliminarUsuario(1L) } returns Response.error(409, "".toResponseBody(null))
            val vm = UsuariosViewModel(api)

            vm.eliminarUsuario(1L)
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "No puedes eliminar tu propia cuenta activa"
        }
    }

    test("eliminarUsuario muestra el código HTTP ante otros errores como 404") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.eliminarUsuario(99L) } returns Response.error(404, "".toResponseBody(null))
            val vm = UsuariosViewModel(api)

            vm.eliminarUsuario(99L)
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "No se pudo eliminar (404)"
        }
    }

    test("eliminarUsuario muestra sin conexión ante IOException") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.eliminarUsuario(2L) } throws IOException("sin red")
            val vm = UsuariosViewModel(api)

            vm.eliminarUsuario(2L)
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "Sin conexión con el servidor"
        }
    }
})