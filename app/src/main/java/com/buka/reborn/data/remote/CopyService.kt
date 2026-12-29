package com.buka.reborn.data.remote

import com.buka.reborn.data.remote.dto.*
import kotlinx.serialization.json.JsonElement
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

/**
 * CopyManga 3.1.1 /api/v3 全量接口声明。
 * 路径逐条来自 copymanga_re 的 libapp.so AOT 字符串池，按漫画 / 轻小说 / 会员 / 社区 / 系统分组。
 * 所有 GET 由协议拦截器自动补 platform=3；所有 POST 由 CopyGateway 自动合并公共 form 字段。
 */
interface CopyService {

    // ==================== 系统 / 动态节点 ====================
    @GET("/api/v3/system/network2")
    suspend fun network2(@Query("platform") platform: Int = 3): Response<ApiEnvelope<NetworkResultDto>>

    @GET("/api/v3/system/config/{configId}")
    suspend fun systemConfig(@Path("configId") configId: String): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v3/system/config/{configId}/{type}")
    suspend fun systemConfigTyped(
        @Path("configId") configId: String,
        @Path("type") type: Int,
    ): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v3/system/appVersion/last")
    suspend fun lastAppVersion(): Response<ApiEnvelope<JsonElement>>

    // ==================== 首页 / 发现 / 排行 ====================
    @GET("/api/v3/h5/homeIndex2")
    suspend fun homeIndex2(
        @Query("platform") platform: Int = 3,
        @Query("in_mainland") inMainland: Boolean? = null,
    ): Response<ApiEnvelope<HomeIndexDto>>

    @GET("/api/v3/h5/cartoonIndex")
    suspend fun cartoonIndex(): Response<ApiEnvelope<HomeIndexDto>>

    @GET("/api/v3/h5/filter/{type}")
    suspend fun h5Filter(@Path("type") type: String): Response<ApiEnvelope<FilterResultDto>>

    @GET("/api/v3/h5/postIndex")
    suspend fun postIndex(): Response<ApiEnvelope<GenericResultsDto>>

    @GET("/api/v3/recs")
    suspend fun recs(
        @Query("pos") pos: String? = null,
        @Query("limit") limit: Int = 21,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<SearchResultDto>>

    /**
     * 排行榜：type 1 漫画 / 5 轻小说；date_type day / week / month / total；
     * audience_type male / female（不传为全部）。
     */
    @GET("/api/v3/ranks")
    suspend fun ranks(
        @Query("type") type: Int? = null,
        @Query("date_type") dateType: String? = null,
        @Query("audience_type") audienceType: String? = null,
        @Query("limit") limit: Int = 21,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<RankDto>>

    @GET("/api/v3/update/newest")
    suspend fun newestUpdates(
        @Query("limit") limit: Int = 21,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<SearchResultDto>>

    @GET("/api/v3/update/post/newest")
    suspend fun newestPosts(
        @Query("limit") limit: Int = 21,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<SearchResultDto>>

    @GET("/api/v3/comics")
    suspend fun comics(
        @Query("limit") limit: Int = 21,
        @Query("offset") offset: Int = 0,
        @Query("ordering") ordering: String? = null,
        @Query("theme") theme: String? = null,
        @Query("region") region: Int? = null,
        @Query("free_type") freeType: Int? = null,
        @Query("years") years: String? = null,
        @Query("finished") finished: Boolean? = null,
        @Query("author") author: String? = null,
    ): Response<ApiEnvelope<SearchResultDto>>

    @GET("/api/v3/cartoons")
    suspend fun cartoons(
        @Query("limit") limit: Int = 21,
        @Query("offset") offset: Int = 0,
        @Query("ordering") ordering: String? = null,
    ): Response<ApiEnvelope<SearchResultDto>>

    @GET("/api/v3/books")
    suspend fun books(
        @Query("limit") limit: Int = 21,
        @Query("offset") offset: Int = 0,
        @Query("ordering") ordering: String? = null,
        @Query("theme") theme: String? = null,
        @Query("finished") finished: Boolean? = null,
    ): Response<ApiEnvelope<SearchResultDto>>

    @GET("/api/v3/theme/{contentType}/count")
    suspend fun themeCount(
        @Path("contentType") contentType: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<GenericResultsDto>>

    @GET("/api/v3/tag/post/count")
    suspend fun postTagCount(): Response<ApiEnvelope<GenericResultsDto>>

    // ==================== 漫画 ====================
    @GET("/api/v3/comic2/{pathWord}")
    suspend fun comicDetail2(
        @Path("pathWord") pathWord: String,
        @Query("in_mainland") inMainland: Boolean? = null,
        @Query("request_id") requestId: String? = null,
    ): Response<ApiEnvelope<ComicDetailDto>>

    @GET("/api/v3/comic/{pathWord}")
    suspend fun comicDetail(
        @Path("pathWord") pathWord: String,
        @Query("in_mainland") inMainland: Boolean? = null,
    ): Response<ApiEnvelope<ComicDetailDto>>

    @GET("/api/v3/comic/{pathWord}/group/{groupPathWord}/chapters")
    suspend fun groupChapters(
        @Path("pathWord") pathWord: String,
        @Path("groupPathWord") groupPathWord: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<ChapterListDto>>

    @GET("/api/v3/comic/{pathWord}/chapters")
    suspend fun allChapters(
        @Path("pathWord") pathWord: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<ChapterListDto>>

    @GET("/api/v3/comic/{pathWord}/chapter2/{chapterUuid}")
    suspend fun chapterContent2(
        @Path("pathWord") pathWord: String,
        @Path("chapterUuid") chapterUuid: String,
        @Query("in_mainland") inMainland: Boolean? = null,
        @Query("request_id") requestId: String? = null,
    ): Response<ApiEnvelope<ChapterContentDto>>

    @GET("/api/v3/comic/{pathWord}/chapter/{chapterUuid}")
    suspend fun chapterContent(
        @Path("pathWord") pathWord: String,
        @Path("chapterUuid") chapterUuid: String,
        @Query("in_mainland") inMainland: Boolean? = null,
    ): Response<ApiEnvelope<ChapterContentDto>>

    @GET("/api/v3/comic/{pathWord}/chapter2download/{chapterUuid}")
    suspend fun chapterDownload2(
        @Path("pathWord") pathWord: String,
        @Path("chapterUuid") chapterUuid: String,
    ): Response<ApiEnvelope<ChapterContentDto>>

    @GET("/api/v3/comic/{pathWord}/chapterdownload/{chapterUuid}")
    suspend fun chapterDownload(
        @Path("pathWord") pathWord: String,
        @Path("chapterUuid") chapterUuid: String,
    ): Response<ApiEnvelope<ChapterContentDto>>

    @GET("/api/v3/cartoon/{pathWord}")
    suspend fun cartoonDetail(
        @Path("pathWord") pathWord: String,
        @Query("in_mainland") inMainland: Boolean? = null,
    ): Response<ApiEnvelope<ComicDetailDto>>

    @GET("/api/v3/search/comic")
    suspend fun searchComic(
        @Query("q") query: String,
        @Query("q_type") queryType: String = "",
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("_update") update: Boolean = true,
        @Query("theme") theme: String? = null,
        @Query("finished") finished: Boolean? = null,
        @Query("ordering") ordering: String? = null,
    ): Response<ApiEnvelope<SearchResultDto>>

    @GET("/api/v3/search/cartoons")
    suspend fun searchCartoons(
        @Query("q") query: String,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<SearchResultDto>>

    // ==================== 轻小说 ====================
    @GET("/api/v3/book/{pathWord}")
    suspend fun bookDetail(
        @Path("pathWord") pathWord: String,
        @Query("in_mainland") inMainland: Boolean? = null,
        @Query("request_id") requestId: String? = null,
    ): Response<ApiEnvelope<BookDetailDto>>

    @GET("/api/v3/book/{pathWord}/volumes")
    suspend fun bookVolumes(@Path("pathWord") pathWord: String): Response<ApiEnvelope<VolumeListDto>>

    @GET("/api/v3/book/{pathWord}/volume/{volumeId}")
    suspend fun bookVolumeContent(
        @Path("pathWord") pathWord: String,
        @Path("volumeId") volumeId: String,
    ): Response<ApiEnvelope<VolumeContentDto>>

    @GET("/api/v3/search/books")
    suspend fun searchBooks(
        @Query("q") query: String,
        @Query("q_type") queryType: String = "",
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<SearchResultDto>>

    // ==================== 账号 / 会员 ====================
    @POST("/api/v3/login")
    suspend fun login(@Body body: RequestBody): Response<ApiEnvelope<LoginResultDto>>

    @POST("/api/v3/register")
    suspend fun register(@Body body: RequestBody): Response<ApiEnvelope<LoginResultDto>>

    @POST("/api/v3/logout")
    suspend fun logout(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v3/member/info")
    suspend fun memberInfo(): Response<ApiEnvelope<MemberInfoDto>>

    @POST("/api/v3/member/update/info")
    suspend fun updateMemberInfo(@Body body: RequestBody): Response<ApiEnvelope<MemberInfoDto>>

    @GET("/api/v3/member/collect/comics")
    suspend fun collectComics(
        @Query("limit") limit: Int = 18,
        @Query("offset") offset: Int = 0,
        @Query("free_type") freeType: Int = 1,
        @Query("ordering") ordering: String = "-datetime_updated",
    ): Response<ApiEnvelope<FavoriteListDto>>

    @POST("/api/v3/member/collect/comic")
    suspend fun collectComic(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v3/member/collect/books")
    suspend fun collectBooks(
        @Query("limit") limit: Int = 18,
        @Query("offset") offset: Int = 0,
        @Query("ordering") ordering: String = "-datetime_updated",
    ): Response<ApiEnvelope<FavoriteListDto>>

    @POST("/api/v3/member/collect/book")
    suspend fun collectBook(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v3/member/collect/cartoons")
    suspend fun collectCartoons(
        @Query("limit") limit: Int = 18,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<FavoriteListDto>>

    @POST("/api/v3/member/collect/cartoon")
    suspend fun collectCartoon(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v3/member/collect/posts")
    suspend fun collectPosts(
        @Query("limit") limit: Int = 18,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<FavoriteListDto>>

    @POST("/api/v3/member/collect/post")
    suspend fun collectPost(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>

    @POST("/api/v3/member/collects/delete")
    suspend fun deleteCollects(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>

    @GET("/api/v3/member/browse/comics")
    suspend fun browseComics(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<FavoriteListDto>>
    @GET("/api/v3/member/browse/cartoons")
    suspend fun browseCartoons(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<FavoriteListDto>>
    @GET("/api/v3/member/browse/books")
    suspend fun browseBooks(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<FavoriteListDto>>
    @GET("/api/v3/member/browse/posts")
    suspend fun browsePosts(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<FavoriteListDto>>

    @POST("/api/v3/member/comment")
    suspend fun postComment(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/comment/report")
    suspend fun reportComment(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/bookcomment")
    suspend fun postBookComment(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/bookcomment/report")
    suspend fun reportBookComment(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/roast")
    suspend fun postRoast(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/roast/report")
    suspend fun reportRoast(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/feedback")
    suspend fun postFeedback(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @GET("/api/v3/member/feedbacks")
    suspend fun feedbacks(): Response<ApiEnvelope<GenericResultsDto>>
    @POST("/api/v3/member/order")
    suspend fun createOrder(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @GET("/api/v3/member/orders")
    suspend fun orders(): Response<ApiEnvelope<GenericResultsDto>>
    @POST("/api/v3/member/post/buy")
    suspend fun buyPost(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/topic/buy")
    suspend fun buyTopic(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/ads/verify")
    suspend fun verifyAds(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/member/mannequin/reward")
    suspend fun claimMannequinReward(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>
    @POST("/api/v3/upload/image/")
    suspend fun uploadImage(@Body body: RequestBody): Response<ApiEnvelope<JsonElement>>

    // ==================== 评论 / 社区 / 扩展 ====================
    @GET("/api/v3/comments")
    suspend fun comments(
        @Query("comic_id") comicId: String? = null,
        @Query("chapter_id") chapterId: String? = null,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<CommentListDto>>

    @GET("/api/v3/comment/config")
    suspend fun commentConfig(): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/bookcomments")
    suspend fun bookComments(
        @Query("book_id") bookId: String? = null,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
    ): Response<ApiEnvelope<CommentListDto>>
    @GET("/api/v3/bookcomment/config")
    suspend fun bookCommentConfig(): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/roasts")
    suspend fun roasts(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/roast/config")
    suspend fun roastConfig(): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/topics")
    suspend fun topics(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<TopicListDto>>
    @GET("/api/v3/topic/{pathWord}")
    suspend fun topicDetail(@Path("pathWord") pathWord: String): Response<ApiEnvelope<TopicDto>>
    @GET("/api/v3/posts")
    suspend fun posts(@Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/post/{pathWord}")
    suspend fun postDetail(@Path("pathWord") pathWord: String): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/search/posts")
    suspend fun searchPosts(@Query("q") query: String, @Query("limit") limit: Int = 20, @Query("offset") offset: Int = 0): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/games")
    suspend fun games(): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/goods")
    suspend fun goods(): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/goods/{pathWord}")
    suspend fun goodsDetail(@Path("pathWord") pathWord: String): Response<ApiEnvelope<GenericResultsDto>>
    @GET("/api/v3/mannequin/rewards")
    suspend fun mannequinRewards(): Response<ApiEnvelope<GenericResultsDto>>

    // ==================== 图片 / TXT CDN 原始字节 ====================
    @GET
    suspend fun rawBytes(@Url url: String): Response<ResponseBody>
}

