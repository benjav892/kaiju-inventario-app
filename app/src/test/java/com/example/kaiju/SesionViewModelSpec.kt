package com.example.kaiju

import com.example.kaiju.model.AuthResponse
import com.example.kaiju.model.LoginRequest
import com.example.kaiju.model.Rol
import com.example.kaiju.model.TipoMovimiento
import com.example.kaiju.model.UsuarioResponse
import com.example.kaiju.remote.KaijuApiClient
import com.example.kaiju.remote.KaijuApiService
import com.example.kaiju.viewmodel.SesionViewModel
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
class SesionViewModelSpec : FunSpec({

    val dispatcher = StandardTestDispatcher()
    beforeTest { Dispatchers.setMain(dispatcher) }
    afterTest {
        Dispatchers.resetMain()
        KaijuApiClient.tokenJwt = null
    }

    test("rechaza correo vacío, formato sin arroba y contraseña vacía sin llamar al backend") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val vm = SesionViewModel(api)

            vm.iniciarSesion { }
            vm.estadoFormulario.value.errores.errorEmail shouldBe "Ingresa tu correo"
            vm.estadoFormulario.value.errores.errorPassword shouldBe "Ingresa tu contraseña"

            vm.actualizarEmail("correo-sin-arroba")
            vm.actualizarPassword("1234")
            vm.iniciarSesion { }
            vm.estadoFormulario.value.errores.errorEmail shouldBe "Formato de correo inválido"
            vm.estadoFormulario.value.errores.errorPassword shouldBe null

            coVerify(exactly = 0) { api.login(any()) }
        }
    }

    test("un 401 del backend muestra correo o contraseña incorrectos") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error401 = HttpException(Response.error<AuthResponse>(401, "".toResponseBody(null)))
            coEvery { api.login(any()) } throws error401
            val vm = SesionViewModel(api)
            vm.actualizarEmail("ana@duoc.cl")
            vm.actualizarPassword("mala")

            vm.iniciarSesion { }
            advanceUntilIdle()

            vm.estadoFormulario.value.cargando shouldBe false
            vm.estadoFormulario.value.errores.errorGeneral shouldBe "Correo o contraseña incorrectos"
            vm.usuarioActivo.value shouldBe null
        }
    }

    test("un 400 del backend también muestra correo o contraseña incorrectos") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error400 = HttpException(Response.error<AuthResponse>(400, "".toResponseBody(null)))
            coEvery { api.login(any()) } throws error400
            val vm = SesionViewModel(api)
            vm.actualizarEmail("ana@duoc.cl")
            vm.actualizarPassword("mala")

            vm.iniciarSesion { }
            advanceUntilIdle()

            vm.estadoFormulario.value.cargando shouldBe false
            vm.estadoFormulario.value.errores.errorGeneral shouldBe "Correo o contraseña incorrectos"
            vm.usuarioActivo.value shouldBe null
        }
    }

    test("un 500 del backend muestra error del servidor con el código HTTP") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            val error500 = HttpException(Response.error<AuthResponse>(500, "".toResponseBody(null)))
            coEvery { api.login(any()) } throws error500
            val vm = SesionViewModel(api)
            vm.actualizarEmail("ana@duoc.cl")
            vm.actualizarPassword("1234")

            vm.iniciarSesion { }
            advanceUntilIdle()

            vm.estadoFormulario.value.cargando shouldBe false
            vm.estadoFormulario.value.errores.errorGeneral shouldBe "Error del servidor (500)"
            vm.usuarioActivo.value shouldBe null
        }
    }

    test("una falla de red muestra no se pudo conectar con el servidor") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.login(any()) } throws IOException("timeout")
            val vm = SesionViewModel(api)
            vm.actualizarEmail("ana@duoc.cl")
            vm.actualizarPassword("1234")

            vm.iniciarSesion { }
            advanceUntilIdle()

            vm.estadoFormulario.value.cargando shouldBe false
            vm.estadoFormulario.value.errores.errorGeneral shouldBe "No se pudo conectar con el servidor"
            vm.usuarioActivo.value shouldBe null
        }
    }

    test("un login correcto como Vendedor deja el rol y permisos restringidos") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.login(LoginRequest("ana@duoc.cl", "1234")) } returns AuthResponse(
                accessToken = "token-vendedor", tokenType = "Bearer", expiresIn = 3600,
                usuario = UsuarioResponse(1, "Ana", "Pérez", "ana@duoc.cl", null, "Vendedor")
            )
            val vm = SesionViewModel(api)
            vm.actualizarEmail("  ana@duoc.cl  ")
            vm.actualizarPassword("1234")

            var exito = false
            vm.iniciarSesion { exito = true }
            advanceUntilIdle()

            exito shouldBe true
            KaijuApiClient.tokenJwt shouldBe "token-vendedor"
            vm.usuarioActivo.value?.nombre shouldBe "Ana Pérez"
            vm.usuarioActivo.value?.rol shouldBe Rol.VENDEDOR
            vm.puedeGestionarUsuarios() shouldBe false
            vm.puedeCrearEditarProductos() shouldBe false
            vm.puedeVerAlertas() shouldBe false
            vm.puedeVerHistorialMovimientos() shouldBe false
            vm.obtenerTiposMovimientoPermitidos() shouldBe listOf(TipoMovimiento.SALIDA_VENTA)
        }
    }

    test("un login correcto como Administrador habilita permisos completos de gestión") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.login(any()) } returns AuthResponse(
                accessToken = "token-admin", tokenType = "Bearer", expiresIn = 3600,
                usuario = UsuarioResponse(2, "Admin", "Kaiju", "admin@duoc.cl", "+56911111111", "Administrador")
            )
            val vm = SesionViewModel(api)
            vm.actualizarEmail("admin@duoc.cl")
            vm.actualizarPassword("1234")

            var exito = false
            vm.iniciarSesion { exito = true }
            advanceUntilIdle()

            exito shouldBe true
            KaijuApiClient.tokenJwt shouldBe "token-admin"
            vm.usuarioActivo.value?.rol shouldBe Rol.ADMINISTRADOR
            vm.puedeGestionarUsuarios() shouldBe true
            vm.puedeCrearEditarProductos() shouldBe true
            vm.puedeVerAlertas() shouldBe true
            vm.puedeVerHistorialMovimientos() shouldBe true
            vm.obtenerTiposMovimientoPermitidos() shouldBe listOf(TipoMovimiento.ENTRADA, TipoMovimiento.AJUSTE)
        }
    }

    test("un login correcto como Encargado de inventario habilita alertas y todos los movimientos") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.login(any()) } returns AuthResponse(
                accessToken = "token-encargado", tokenType = "Bearer", expiresIn = 3600,
                usuario = UsuarioResponse(3, "Luis", "Soto", "luis@duoc.cl", null, "Encargado de inventario")
            )
            val vm = SesionViewModel(api)
            vm.actualizarEmail("luis@duoc.cl")
            vm.actualizarPassword("1234")

            vm.iniciarSesion { }
            advanceUntilIdle()

            vm.usuarioActivo.value?.rol shouldBe Rol.ENCARGADO_INVENTARIO
            vm.puedeGestionarUsuarios() shouldBe false
            vm.puedeCrearEditarProductos() shouldBe false
            vm.puedeVerAlertas() shouldBe true
            vm.puedeVerHistorialMovimientos() shouldBe false
            vm.obtenerTiposMovimientoPermitidos() shouldBe TipoMovimiento.entries
        }
    }

    test("cerrarSesion limpia token JWT, usuario activo, formulario y permisos") {
        runTest(dispatcher) {
            val api = mockk<KaijuApiService>()
            coEvery { api.login(any()) } returns AuthResponse(
                accessToken = "token-admin", tokenType = "Bearer", expiresIn = 3600,
                usuario = UsuarioResponse(2, "Admin", "Kaiju", "admin@duoc.cl", null, "Administrador")
            )
            val vm = SesionViewModel(api)
            vm.actualizarEmail("admin@duoc.cl")
            vm.actualizarPassword("1234")
            vm.iniciarSesion { }
            advanceUntilIdle()

            vm.cerrarSesion()

            KaijuApiClient.tokenJwt shouldBe null
            vm.usuarioActivo.value shouldBe null
            vm.estadoFormulario.value.email shouldBe ""
            vm.estadoFormulario.value.password shouldBe ""
            vm.puedeGestionarUsuarios() shouldBe false
            vm.puedeVerAlertas() shouldBe false
            vm.obtenerTiposMovimientoPermitidos() shouldBe emptyList()
        }
    }
})