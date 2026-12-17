package com.example.data.remote

import com.example.config.ApiConfig
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Url

interface PrototypeApiService {

    @Headers("Cache-Control: no-cache, no-store")
    @GET
    suspend fun fetchSubassemblies(
        @Url url: String = ApiConfig.API_URL,
    ): List<SubassemblyDto>
}
