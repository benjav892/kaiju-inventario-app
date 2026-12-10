package com.example.kaiju

import com.example.kaiju.model.PokemonDto
import com.example.kaiju.remote.PokeApi
import com.example.kaiju.repository.PokemonRepository
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import java.io.IOException

class PokemonRepositorySpec : FunSpec({

    test("buscar normaliza espacios y mayúsculas antes de consultar la API") {
        runTest {
            val api = mockk<PokeApi>()
            val pikachu = mockk<PokemonDto> {
                every { id } returns 25
                every { name } returns "pikachu"
            }
            coEvery { api.obtenerPokemon("pikachu") } returns pikachu
            val repo = PokemonRepository(api)

            val resultado = repo.buscar("  PiKaChU  ")

            resultado shouldBe pikachu
            coVerify(exactly = 1) { api.obtenerPokemon("pikachu") }
        }
    }

    test("buscar reutiliza la caché por nombre y por número sin repetir llamadas a la API") {
        runTest {
            val api = mockk<PokeApi>()
            val pikachu = mockk<PokemonDto> {
                every { id } returns 25
                every { name } returns "pikachu"
            }
            coEvery { api.obtenerPokemon("pikachu") } returns pikachu
            val repo = PokemonRepository(api)

            val primero = repo.buscar("pikachu")
            val porNumero = repo.buscar("25")
            val porMayusculas = repo.buscar("PIKACHU")

            primero shouldBe pikachu
            porNumero shouldBe pikachu
            porMayusculas shouldBe pikachu
            coVerify(exactly = 1) { api.obtenerPokemon("pikachu") }
        }
    }

    test("buscar por número también guarda el nombre del Pokémon en caché") {
        runTest {
            val api = mockk<PokeApi>()
            val bulbasaur = mockk<PokemonDto> {
                every { id } returns 1
                every { name } returns "bulbasaur"
            }
            coEvery { api.obtenerPokemon("1") } returns bulbasaur
            val repo = PokemonRepository(api)

            val primero = repo.buscar("1")
            val segundo = repo.buscar("bulbasaur")

            primero shouldBe bulbasaur
            segundo shouldBe bulbasaur
            coVerify(exactly = 1) { api.obtenerPokemon("1") }
        }
    }

    test("buscar propaga errores de red y permite reintentar luego sin contaminar la caché") {
        runTest {
            val api = mockk<PokeApi>()
            val pikachu = mockk<PokemonDto> {
                every { id } returns 25
                every { name } returns "pikachu"
            }
            coEvery { api.obtenerPokemon("pikachu") } throws IOException("sin red") andThen pikachu
            val repo = PokemonRepository(api)

            shouldThrow<IOException> {
                repo.buscar("pikachu")
            }

            val recuperado = repo.buscar("pikachu")
            recuperado shouldBe pikachu
            coVerify(exactly = 2) { api.obtenerPokemon("pikachu") }
        }
    }
})