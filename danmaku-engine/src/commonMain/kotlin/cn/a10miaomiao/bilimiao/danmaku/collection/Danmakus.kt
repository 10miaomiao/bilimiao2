package cn.a10miaomiao.bilimiao.danmaku.collection

import cn.a10miaomiao.bilimiao.danmaku.model.BaseDanmaku
import cn.a10miaomiao.bilimiao.danmaku.model.Danmaku
import cn.a10miaomiao.bilimiao.danmaku.model.IDanmakus
import cn.a10miaomiao.bilimiao.danmaku.platform.PlatformLock
import cn.a10miaomiao.bilimiao.danmaku.platform.platformSynchronized
import kotlin.concurrent.Volatile

/**
 * 弹幕集合实现
 */
class Danmakus : IDanmakus {

    var items: MutableCollection<BaseDanmaku>? = null
        private set

    private var subItems: Danmakus? = null
    private var startItem: BaseDanmaku? = null
    private var endItem: BaseDanmaku? = null

    @Volatile
    private var mSize: Int = 0
    private var mSortType: Int = IDanmakus.ST_BY_TIME
    private var mComparator: IDanmakus.BaseComparator? = null
    private var mDuplicateMergingEnabled: Boolean = false
    private val mLockObject = PlatformLock()

    constructor() : this(IDanmakus.ST_BY_TIME, false)

    constructor(sortType: Int) : this(sortType, false)

    constructor(sortType: Int, duplicateMergingEnabled: Boolean) : this(sortType, duplicateMergingEnabled, null)

    constructor(sortType: Int, duplicateMergingEnabled: Boolean, baseComparator: IDanmakus.BaseComparator?) {
        var comparator: IDanmakus.BaseComparator? = null
        if (sortType == IDanmakus.ST_BY_TIME) {
            comparator = baseComparator ?: IDanmakus.TimeComparator(duplicateMergingEnabled)
        } else if (sortType == IDanmakus.ST_BY_YPOS) {
            comparator = IDanmakus.YPosComparator(duplicateMergingEnabled)
        } else if (sortType == IDanmakus.ST_BY_YPOS_DESC) {
            comparator = IDanmakus.YPosDescComparator(duplicateMergingEnabled)
        }
        if (sortType == IDanmakus.ST_BY_LIST) {
            items = mutableListOf()
        } else {
            mDuplicateMergingEnabled = duplicateMergingEnabled
            comparator!!.setDuplicateMergingEnabled(duplicateMergingEnabled)
            items = SortedListSet(comparator)
            mComparator = comparator
        }
        mSortType = sortType
        mSize = 0
    }

    constructor(items: MutableCollection<BaseDanmaku>) {
        setItems(items)
    }

    constructor(duplicateMergingEnabled: Boolean) : this(IDanmakus.ST_BY_TIME, duplicateMergingEnabled)

    fun setItems(newItems: Collection<BaseDanmaku>?) {
        var actualItems = newItems
        if (mDuplicateMergingEnabled && mSortType != IDanmakus.ST_BY_LIST) {
            platformSynchronized(mLockObject) {
                this.items?.clear()
                this.items?.addAll(actualItems ?: emptyList())
                actualItems = this.items
            }
        } else {
            this.items = actualItems as? MutableCollection<BaseDanmaku>
        }
        if (actualItems is List<*>) {
            mSortType = IDanmakus.ST_BY_LIST
        }
        mSize = actualItems?.size ?: 0
    }

    override fun addItem(item: BaseDanmaku): Boolean {
        platformSynchronized(mLockObject) {
            if (items != null) {
                try {
                    if (items!!.add(item)) {
                        mSize += 1
                        return true
                    }
                } catch (_: Exception) {
                }
            }
        }
        return false
    }

    override fun removeItem(item: BaseDanmaku): Boolean {
        // 必须用弹幕时钟轴判断：这里的集合是按 getTop() 排序的有序集合，
        // 一旦错误地把还在飞行的弹幕标记为不可见，重新 layout 会让它的 y 变化，
        // 有序集合的内部结构随之损坏，之后遍历顺序错乱、轨道分配全乱（弹幕上下跳行）
        if (item.isRenderOutside()) {
            item.setVisibility(false)
        }
        platformSynchronized(mLockObject) {
            if (items?.remove(item) == true) {
                mSize -= 1
                return true
            }
        }
        return false
    }

    override fun sub(startTime: Long, endTime: Long): IDanmakus? {
        if (items == null || items!!.isEmpty()) return null
        if (subItems == null) {
            if (mSortType == IDanmakus.ST_BY_LIST) {
                subItems = Danmakus(IDanmakus.ST_BY_LIST)
                platformSynchronized(mLockObject) {
                    subItems!!.setItems(items!!)
                }
            } else {
                subItems = Danmakus(mDuplicateMergingEnabled)
            }
        }
        if (mSortType == IDanmakus.ST_BY_LIST) {
            return subItems
        }
        if (startItem == null) startItem = createItem("start")
        if (endItem == null) endItem = createItem("end")

        val currentSubItems = subItems
        if (currentSubItems != null) {
            val dtime = startTime - startItem!!.getTime()
            if (dtime >= 0 && endTime <= endItem!!.getTime()) {
                return currentSubItems
            }
        }

        startItem!!.setTime(startTime)
        endItem!!.setTime(endTime)
        platformSynchronized(mLockObject) {
            @Suppress("UNCHECKED_CAST")
            subItems!!.setItems((items as SortedListSet<BaseDanmaku>).subSet(startItem!!, endItem!!))
        }
        return subItems
    }

    private fun createItem(text: String): BaseDanmaku = Danmaku(text)

    override fun size(): Int = mSize

    override fun clear() {
        platformSynchronized(mLockObject) {
            items?.clear()
            mSize = 0
        }
        if (subItems != null) {
            subItems = null
            startItem = createItem("start")
            endItem = createItem("end")
        }
    }

    override fun first(): BaseDanmaku? {
        val current = items ?: return null
        if (current.isEmpty()) return null
        return when (current) {
            is SortedListSet<BaseDanmaku> -> current.firstOrNull()
            else -> current.firstOrNull()
        }
    }

    override fun last(): BaseDanmaku? {
        val current = items ?: return null
        if (current.isEmpty()) return null
        return when (current) {
            is SortedListSet<BaseDanmaku> -> current.lastOrNull()
            else -> current.lastOrNull()
        }
    }

    override fun contains(item: BaseDanmaku): Boolean {
        return items?.contains(item) == true
    }

    override fun isEmpty(): Boolean {
        return items == null || items!!.isEmpty()
    }

    override fun setSubItemsDuplicateMergingEnabled(enable: Boolean) {
        mDuplicateMergingEnabled = enable
        startItem = null
        endItem = null
        if (subItems == null) {
            subItems = Danmakus(enable)
        }
        subItems!!.mDuplicateMergingEnabled = enable
        subItems!!.mComparator?.setDuplicateMergingEnabled(enable)
    }

    override fun getCollection(): MutableCollection<BaseDanmaku> = items ?: mutableListOf()

    override fun forEachSync(consumer: IDanmakus.Consumer<in BaseDanmaku, *>) {
        platformSynchronized(mLockObject) {
            forEach(consumer)
        }
    }

    override fun forEach(consumer: IDanmakus.Consumer<in BaseDanmaku, *>) {
        consumer.before()
        val it = items?.iterator() ?: return
        while (it.hasNext()) {
            val next = it.next()
            val action = consumer.accept(next)
            when (action) {
                IDanmakus.Consumer.ACTION_BREAK -> break
                IDanmakus.Consumer.ACTION_REMOVE -> {
                    it.remove()
                    mSize -= 1
                }
                IDanmakus.Consumer.ACTION_REMOVE_AND_BREAK -> {
                    it.remove()
                    mSize -= 1
                    break
                }
            }
        }
        consumer.after()
    }

    override fun obtainSynchronizer(): PlatformLock = mLockObject
}
