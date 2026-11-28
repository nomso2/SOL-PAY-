package com.example.supabase

import com.example.BuildConfig
import com.example.data.PaymentEntity
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

data class PaymentTransaction(
    val id: String,
    val sender: String,
    val recipient: String,
    val amountLamports: Long,
    val status: String,
    val createdAt: Long
) {
    fun toSupabaseRecord(): SupabasePaymentRecord = SupabasePaymentRecord(
        id = id,
        sender = sender,
        recipient = recipient,
        amount_lamports = amountLamports,
        status = status,
        created_at = createdAt
    )

    companion object {
        fun fromPaymentEntity(entity: PaymentEntity): PaymentTransaction = PaymentTransaction(
            id = entity.paymentId,
            sender = entity.senderAddress,
            recipient = entity.receiverAddress,
            amountLamports = entity.amountLamports,
            status = entity.status,
            createdAt = entity.createdAtMs
        )
    }
}

data class SupabasePaymentRecord(
    val id: String,
    val sender: String,
    val recipient: String,
    val amount_lamports: Long,
    val status: String,
    val created_at: Long
) {
    fun toPaymentTransaction(): PaymentTransaction = PaymentTransaction(
        id = id,
        sender = sender,
        recipient = recipient,
        amountLamports = amount_lamports,
        status = status,
        createdAt = created_at
    )
}

interface SupabaseApiService {
    @GET("rest/v1/payments?select=*")
    suspend fun getPayments(
        @Header("apikey") apiKey: String = BuildConfig.SUPABASE_ANON_KEY,
        @Header("Authorization") auth: String = "Bearer ${BuildConfig.SUPABASE_ANON_KEY}"
    ): List<SupabasePaymentRecord>

    @POST("rest/v1/payments")
    suspend fun insertPayment(
        @Header("apikey") apiKey: String = BuildConfig.SUPABASE_ANON_KEY,
        @Header("Authorization") auth: String = "Bearer ${BuildConfig.SUPABASE_ANON_KEY}",
        @Header("Prefer") prefer: String = "return=representation",
        @Body record: SupabasePaymentRecord
    ): List<SupabasePaymentRecord>
}

object SupabaseClient {
    val api: SupabaseApiService by lazy {
        val url = if (BuildConfig.SUPABASE_URL.isNotBlank()) BuildConfig.SUPABASE_URL else "https://placeholder.supabase.co/"
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logger)
            .build()

        Retrofit.Builder()
            .baseUrl(url)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(SupabaseApiService::class.java)
    }
}
