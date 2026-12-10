package com.example.kaiju

import com.example.kaiju.model.PokemonDto
import com.example.kaiju.repository.RepositorioPokemon
import com.example.kaiju.viewmodel.PokedexViewModel
import com.google.gson.JsonParseException
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PokedexViewModelSpec : FunSpec({

    val dispatcher = StandardTestDispatcher()
    beforeTest { Dispatchers.setMain(dispatcher) }
    afterTest { Dispatchers.resetMain() }

    test("buscar rechaza consulta vacía sin llamar al repositorio") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("   ")
            vm.buscar()

            vm.uiState.value.error shouldBe "Escribe un nombre o número."
            vm.uiState.value.pokemon shouldBe null
            coVerify(exactly = 0) { repo.buscar(any()) }
        }
    }

    test("buscar consulta al repositorio y guarda el Pokémon encontrado") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            val pikachu = mockk<PokemonDto>()
            coEvery { repo.buscar("pikachu") } returns pikachu
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("  pikachu  ")
            vm.buscar()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe null
            vm.uiState.value.pokemon shouldBe pikachu
        }
    }

    test("mientras está cargando ignora cambios de consulta y solicitudes simultáneas") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            val pikachu = mockk<PokemonDto>()
            val respuestaPendiente = CompletableDeferred<PokemonDto>()
            coEvery { repo.buscar("pikachu") } coAnswers { respuestaPendiente.await() }
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("pikachu")
            vm.buscar()

            vm.uiState.value.cargando shouldBe true
            vm.actualizarConsulta("charmander")
            vm.buscar()
            vm.uiState.value.consulta shouldBe "pikachu"

            runCurrent()
            coVerify(exactly = 1) { repo.buscar("pikachu") }

            respuestaPendiente.complete(pikachu)
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.pokemon shouldBe pikachu
        }
    }

    test("un error 404 muestra mensaje de Pokémon no encontrado") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            val error404 = HttpException(Response.error<PokemonDto>(404, "".toResponseBody(null)))
            coEvery { repo.buscar("inexistente") } throws error404
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("inexistente")
            vm.buscar()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.pokemon shouldBe null
            vm.uiState.value.error shouldBe "No encontré ese Pokémon. Revisa el nombre o número."
        }
    }

    test("un error HTTP distinto de 404 muestra el código devuelto por el servidor") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            val error503 = HttpException(Response.error<PokemonDto>(503, "".toResponseBody(null)))
            coEvery { repo.buscar("pikachu") } throws error503
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("pikachu")
            vm.buscar()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "El servidor respondió con error 503. Intenta nuevamente."
        }
    }

    test("una falla de red muestra mensaje de sin conexión") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            coEvery { repo.buscar("pikachu") } throws IOException("timeout")
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("pikachu")
            vm.buscar()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "No pude conectar. Revisa internet e intenta nuevamente."
        }
    }

    test("un JSON mal formado muestra mensaje de formato inesperado") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            coEvery { repo.buscar("pikachu") } throws JsonParseException("json invalido")
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("pikachu")
            vm.buscar()
            advanceUntilIdle()

            vm.uiState.value.cargando shouldBe false
            vm.uiState.value.error shouldBe "La respuesta no tiene el formato esperado."
        }
    }

    test("una cancelación de corrutina no se trata como error de conexión") {
        runTest(dispatcher) {
            val repo = mockk<RepositorioPokemon>()
            coEvery { repo.buscar("pikachu") } throws CancellationException("cancelada")
            val vm = PokedexViewModel(repo)

            vm.actualizarConsulta("pikachu")
            vm.buscar()
            advanceUntilIdle()

            vm.uiState.value.error shouldBe null
            vm.uiState.value.pokemon shouldBe null
        }
    }
})