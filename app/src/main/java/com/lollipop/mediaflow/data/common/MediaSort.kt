package com.lollipop.mediaflow.data.common

/**
 * 媒体排序（跨来源通用，基于 [Sortable] 契约）。
 *
 * 入参是 [Sortable] 而非 `LMedia`：远程文件夹同样参与排序（首页行与详情页），
 * 但它不是媒体。`LMedia` 已继承 [Sortable]，因此既有调用方（如 `MediaView`）无需改动。
 */
sealed class MediaSort(val key: String) {

    companion object {
        fun findByKey(key: String): MediaSort? {
            return when (key) {
                DateAsc.key -> DateAsc
                NameAsc.key -> NameAsc
                DateDesc.key -> DateDesc
                NameDesc.key -> NameDesc
                Random.key -> Random
                else -> null
            }
        }

        /**
         * 详情页提供的四项（不含随机）。
         *
         * 必须**懒初始化**：若在伴生对象初始化时直接引用 [NameAsc] 等嵌套单例，
         * 会与「嵌套单例初始化 → 父类初始化 → 伴生对象初始化」形成循环，
         * 列表里拿到的会是 null（真机上表现为 `MediaSort.getKey()` 空指针）。
         */
        val browseOptions: List<MediaSort> by lazy {
            listOf(NameAsc, NameDesc, DateAsc, DateDesc)
        }
    }

    abstract fun sort(fileList: ArrayList<out Sortable>)

    object DateAsc : MediaSort(key = "date_asc") {
        override fun sort(fileList: ArrayList<out Sortable>) {
            fileList.sortBy { it.lastModified }
        }
    }

    object NameAsc : MediaSort(key = "name_asc") {
        override fun sort(fileList: ArrayList<out Sortable>) {
            fileList.sortBy { it.name }
        }
    }

    object DateDesc : MediaSort(key = "date_desc") {
        override fun sort(fileList: ArrayList<out Sortable>) {
            fileList.sortByDescending { it.lastModified }
        }
    }

    object NameDesc : MediaSort(key = "name_desc") {
        override fun sort(fileList: ArrayList<out Sortable>) {
            fileList.sortByDescending { it.name }
        }
    }

    object Random : MediaSort(key = "random") {
        override fun sort(fileList: ArrayList<out Sortable>) {
            fileList.shuffle()
        }
    }

}
