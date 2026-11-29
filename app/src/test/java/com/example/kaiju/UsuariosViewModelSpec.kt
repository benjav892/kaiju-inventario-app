package com.example.kaiju

import com.example.kaiju.model.UsuarioResponse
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
})