package com.example.data.remote

import com.example.config.ApiConfig
import retrofit2.http.GET
import retrofit2.http.Url

interface PrototypeApiService {

    @GET
    suspend fun fetchSubassemblies(
        @Url url: String = ApiConfig.API_URL,
    ): List<SubassemblyDto>
}
