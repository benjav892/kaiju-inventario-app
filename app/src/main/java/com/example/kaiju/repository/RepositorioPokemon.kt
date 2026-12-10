package com.example.kaiju.repository

import com.example.kaiju.model.PokemonDto

interface RepositorioPokemon {
    suspend fun buscar(entrada: String): PokemonDto
}