package com.cooperwaters.core.net

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

const val IDEMPOTENCY_HEADER = "Idempotency-Key"

/** Public auth endpoints. Served by a client WITHOUT the token authenticator. */
interface AuthApi {
    @POST("auth/otp/request")
    suspend fun requestOtp(@Body body: OtpRequest): OtpRequestResponse

    @POST("auth/otp/verify")
    suspend fun verifyOtp(@Body body: OtpVerifyRequest): AuthResponse

    @POST("auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): TokenPair

    @POST("auth/logout")
    suspend fun logout(@Body body: RefreshRequest): Response<Unit>
}

interface CustomerApi {
    @GET("customer/me")
    suspend fun me(): CustomerProfile

    @PATCH("customer/me")
    suspend fun updateMe(@Body body: UpdateProfileRequest): CustomerProfile

    /** Profile picture: the JPEG bytes as the body. */
    @PUT("customer/me/avatar")
    suspend fun setAvatar(@Body body: okhttp3.RequestBody): AvatarResult

    @DELETE("customer/me/avatar")
    suspend fun removeAvatar(): AvatarResult

    @PUT("customer/me/push-token")
    suspend fun setPushToken(@Body body: PushTokenRequest): Response<Unit>

    @GET("customer/config")
    suspend fun config(): CustomerConfig

    @GET("customer/locations")
    suspend fun locations(): List<SavedLocation>

    @POST("customer/locations")
    suspend fun addLocation(@Body body: LocationRequest): SavedLocation

    @PATCH("customer/locations/{id}")
    suspend fun updateLocation(@Path("id") id: String, @Body body: LocationRequest): SavedLocation

    @DELETE("customer/locations/{id}")
    suspend fun deleteLocation(@Path("id") id: String): Response<Unit>

    @GET("customer/packages")
    suspend fun packages(): List<WaterPackage>

    @POST("customer/quote")
    suspend fun quote(@Body body: QuoteRequest): Quote

    /** Idempotent: reuse the same key for every retry of one "Place order" tap. */
    @POST("customer/orders")
    suspend fun createOrder(@Header(IDEMPOTENCY_HEADER) key: String, @Body body: CreateOrderRequest): CreateOrderResponse

    @GET("customer/orders")
    suspend fun orders(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<Order>

    @GET("customer/orders/{id}")
    suspend fun order(@Path("id") id: String): Order

    @GET("customer/orders/{id}/eta")
    suspend fun eta(@Path("id") id: String): Eta

    @POST("customer/orders/{id}/receipt")
    suspend fun sendReceipt(@Path("id") id: String, @Body body: SendReceiptRequest): ReceiptSent

    /** Idempotent: retry starting a cell money collection. */
    @POST("customer/orders/{id}/payment")
    suspend fun startPayment(@Header(IDEMPOTENCY_HEADER) key: String, @Path("id") id: String, @Body body: StartPaymentRequest): Payment

    /** Body is the payment view or `null`; decode with [decodeNullable]. */
    @GET("customer/orders/{id}/payment")
    suspend fun payment(@Path("id") id: String): Response<ResponseBody>

    @POST("customer/orders/{id}/cancel")
    suspend fun cancel(@Path("id") id: String, @Body body: CancelRequest): Order

    @POST("customer/orders/{id}/confirm")
    suspend fun confirm(@Path("id") id: String): Order

    @POST("customer/orders/{id}/rating")
    suspend fun rate(@Path("id") id: String, @Body body: RateRequest): Rating

    @POST("customer/orders/{id}/disputes")
    suspend fun dispute(@Path("id") id: String, @Body body: DisputeRequest): Dispute

    // Wallet: cash / bank transfer / cell money top-ups, approved by an admin.
    @GET("customer/wallet")
    suspend fun wallet(): CustomerWallet

    @GET("customer/wallet/entries")
    suspend fun walletEntries(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<LedgerEntry>

    @GET("customer/wallet/topups")
    suspend fun walletTopups(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<Topup>

    /** Idempotent: reuse the key when retrying the same top-up. */
    @POST("customer/wallet/topups")
    suspend fun topup(@Header(IDEMPOTENCY_HEADER) key: String, @Body body: TopupRequest): Topup

    // Offers
    @GET("customer/offers")
    suspend fun offers(): List<PromoOffer>

    @POST("customer/offers/check")
    suspend fun checkOffer(@Body body: PromoCheckRequest): PromoOffer

    // Refer & Earn
    @GET("customer/referral")
    suspend fun referral(): ReferralInfo

    @POST("customer/referral/apply")
    suspend fun applyReferral(@Body body: ReferralApplyRequest): ReferralInfo

    // Inbox & chat
    @GET("customer/inbox")
    suspend fun inbox(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<InboxItem>

    @GET("customer/chats")
    suspend fun chats(): List<ChatConversation>

    // Google Maps address search (the key stays on the server). 503 geo_unavailable when not set up.
    @GET("geo/status")
    suspend fun geoStatus(): GeoStatus

    @GET("geo/search")
    suspend fun geoSearch(@Query("q") q: String, @Query("lat") lat: Double? = null, @Query("lng") lng: Double? = null): GeoSearchResult

    @GET("geo/reverse")
    suspend fun geoReverse(@Query("lat") lat: Double, @Query("lng") lng: Double): GeoReverseResult

    @GET("customer/orders/{id}/messages")
    suspend fun messages(@Path("id") orderId: String): ChatThread

    @POST("customer/orders/{id}/messages")
    suspend fun sendMessage(@Path("id") orderId: String, @Body body: ChatSendRequest): ChatMessage
}

interface DriverApi {
    @GET("driver/me")
    suspend fun me(): DriverProfile

    @PATCH("driver/me")
    suspend fun updateMe(@Body body: UpdateProfileRequest): DriverProfile

    /** Profile picture: the JPEG bytes as the body. */
    @PUT("driver/me/avatar")
    suspend fun setAvatar(@Body body: okhttp3.RequestBody): AvatarResult

    @DELETE("driver/me/avatar")
    suspend fun removeAvatar(): AvatarResult

    @PUT("driver/me/push-token")
    suspend fun setPushToken(@Body body: PushTokenRequest): Response<Unit>

    @GET("driver/config")
    suspend fun config(): DriverConfig

    @POST("driver/uploads")
    suspend fun requestUpload(@Body body: UploadRequest): UploadTicket

    /** Fallback when the presigned PUT to S3 fails: send the bytes through the API instead. */
    @POST("driver/uploads/direct")
    suspend fun uploadDirect(
        @Query("purpose") purpose: String,
        @Header("X-Upload-Fallback-Reason") reason: String?,
        @Body body: okhttp3.RequestBody,
    ): DirectUploadResult

    @POST("driver/documents")
    suspend fun submitDocument(@Body body: SubmitDocumentRequest): DriverDocument

    @PUT("driver/truck")
    suspend fun putTruck(@Body body: TruckRequest): Truck

    @GET("driver/depots")
    suspend fun depots(): List<Depot>

    @POST("driver/online")
    suspend fun goOnline(@Body body: PositionRequest): DriverProfile

    @POST("driver/offline")
    suspend fun goOffline(): DriverProfile

    @POST("driver/location")
    suspend fun sendLocations(@Body body: LocationBatch): LocationAck

    @GET("driver/offers")
    suspend fun offers(): List<Offer>

    /** Idempotent, first-come-first-served. 409 `order_taken` when another driver won. */
    @POST("driver/orders/{id}/accept")
    suspend fun accept(@Header(IDEMPOTENCY_HEADER) key: String, @Path("id") orderId: String): Order

    @POST("driver/orders/{id}/decline")
    suspend fun decline(@Path("id") orderId: String): Response<Unit>

    /** Body is the active order or `null`; decode with [decodeNullable]. */
    @GET("driver/orders/active")
    suspend fun activeOrder(): Response<ResponseBody>

    @GET("driver/orders")
    suspend fun orders(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<Order>

    @GET("driver/orders/{id}")
    suspend fun order(@Path("id") id: String): Order

    @GET("driver/orders/{id}/eta")
    suspend fun eta(@Path("id") id: String): Eta

    @GET("driver/vehicle-types")
    suspend fun vehicleTypes(): List<VehicleType>

    // Manual booking: the driver books water for a customer by phone; the job is theirs straight away.
    @GET("driver/booking-options")
    suspend fun bookingOptions(): BookingOptions

    @GET("driver/customers/lookup")
    suspend fun lookupCustomer(@Query("phone") phone: String): CustomerLookup

    /** Idempotent. Returns the new job (already accepted by this driver). */
    @POST("driver/bookings")
    suspend fun book(@Header(IDEMPOTENCY_HEADER) key: String, @Body body: DriverBookingRequest): Order

    /** Booked order not paid yet: send the cell money request again, or take cash instead. */
    @POST("driver/orders/{id}/payment")
    suspend fun orderPayment(@Header(IDEMPOTENCY_HEADER) key: String, @Path("id") id: String, @Body body: DriverOrderPaymentRequest): DriverOrderPaymentResult

    @GET("geo/status")
    suspend fun geoStatus(): GeoStatus

    @GET("geo/search")
    suspend fun geoSearch(@Query("q") q: String, @Query("lat") lat: Double? = null, @Query("lng") lng: Double? = null): GeoSearchResult

    @GET("geo/reverse")
    suspend fun geoReverse(@Query("lat") lat: Double, @Query("lng") lng: Double): GeoReverseResult

    @POST("driver/orders/{id}/signature")
    suspend fun signature(@Path("id") id: String, @Body body: SignatureRequest): SignatureSaved

    @POST("driver/orders/{id}/receipt")
    suspend fun sendReceipt(@Path("id") id: String, @Body body: SendReceiptRequest): ReceiptSent

    @POST("driver/orders/{id}/arrive-depot")
    suspend fun arriveDepot(@Path("id") id: String, @Body body: PositionRequest): Order

    @POST("driver/orders/{id}/loaded")
    suspend fun loaded(@Path("id") id: String, @Body body: PositionRequest): Order

    @POST("driver/orders/{id}/arrived")
    suspend fun arrived(@Path("id") id: String, @Body body: OptionalPositionRequest): Order

    @POST("driver/orders/{id}/delivered")
    suspend fun delivered(@Path("id") id: String, @Body body: DeliveredRequest): Order

    @POST("driver/orders/{id}/issues")
    suspend fun reportIssue(@Path("id") id: String, @Body body: DisputeRequest): Dispute

    @GET("driver/wallet")
    suspend fun wallet(): WalletSummary

    @GET("driver/wallet/entries")
    suspend fun walletEntries(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<LedgerEntry>

    /** Idempotent. */
    @POST("driver/wallet/topups")
    suspend fun topup(@Header(IDEMPOTENCY_HEADER) key: String, @Body body: TopupRequest): TopupResponse

    @GET("driver/wallet/topups")
    suspend fun topups(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<Topup>

    /** Idempotent. */
    @POST("driver/wallet/withdrawals")
    suspend fun withdraw(@Header(IDEMPOTENCY_HEADER) key: String, @Body body: WithdrawalRequest): Payout

    @GET("driver/wallet/withdrawals")
    suspend fun withdrawals(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<Payout>

    /** period = today | week | month */
    @GET("driver/earnings")
    suspend fun earnings(@Query("period") period: String): Earnings

    // Chat with the customer
    /** Announcements: push messages Cooper Waters sent to drivers. */
    @GET("driver/inbox")
    suspend fun inbox(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int? = null): Page<InboxItem>

    @GET("driver/chats")
    suspend fun chats(): List<ChatConversation>

    @GET("driver/orders/{id}/messages")
    suspend fun messages(@Path("id") orderId: String): ChatThread

    @POST("driver/orders/{id}/messages")
    suspend fun sendMessage(@Path("id") orderId: String, @Body body: ChatSendRequest): ChatMessage
}
