package cn.a10miaomiao.bilimiao.danmaku.collection

/**
 * 纯 Kotlin 实现的有序去重集合，用于替代 `java.util.TreeSet`。
 *
 * 按 [comparator] 保持升序排列，`comparator.compare(a, b) == 0` 视为重复元素。
 * 支持 O(log n) 的 `subSet(fromElement, toElement)` 范围切片以及迭代器的 `remove()`。
 */
internal class SortedListSet<T>(
    private val comparator: Comparator<T>,
    initialData: List<T> = emptyList(),
) : MutableCollection<T> {

    private val data: ArrayList<T> = ArrayList(initialData)

    override val size: Int
        get() = data.size

    override fun isEmpty(): Boolean = data.isEmpty()

    override fun contains(element: T): Boolean {
        return data.binarySearch(element, comparator) >= 0 || data.contains(element)
    }

    override fun containsAll(elements: Collection<T>): Boolean {
        return elements.all { contains(it) }
    }

    override fun add(element: T): Boolean {
        val index = data.binarySearch(element, comparator)
        if (index >= 0) {
            return false
        }
        val insertIndex = -(index + 1)
        data.add(insertIndex, element)
        return true
    }

    override fun addAll(elements: Collection<T>): Boolean {
        var modified = false
        for (item in elements) {
            if (add(item)) {
                modified = true
            }
        }
        return modified
    }

    override fun remove(element: T): Boolean {
        val index = data.binarySearch(element, comparator)
        if (index >= 0) {
            data.removeAt(index)
            return true
        }
        // 兜底：若元素参与排序的属性已变更，退回线性移除
        return data.remove(element)
    }

    override fun removeAll(elements: Collection<T>): Boolean {
        var modified = false
        for (item in elements) {
            if (remove(item)) {
                modified = true
            }
        }
        return modified
    }

    override fun retainAll(elements: Collection<T>): Boolean {
        val retained = elements.toSet()
        return data.retainAll { it in retained }
    }

    override fun clear() {
        data.clear()
    }

    override fun iterator(): MutableIterator<T> = data.iterator()

    fun firstOrNull(): T? = data.firstOrNull()

    fun lastOrNull(): T? = data.lastOrNull()

    /**
     * 返回区间 `[fromElement, toElement)` 内的有序子集（左闭右开，与 TreeSet.subSet 一致）。
     */
    fun subSet(fromElement: T, toElement: T): SortedListSet<T> {
        if (data.isEmpty() || comparator.compare(fromElement, toElement) >= 0) {
            return SortedListSet(comparator)
        }
        val start = lowerBound(fromElement)
        val end = lowerBound(toElement)
        if (start >= end) {
            return SortedListSet(comparator)
        }
        return SortedListSet(comparator, data.subList(start, end))
    }

    private fun lowerBound(target: T): Int {
        var low = 0
        var high = data.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (comparator.compare(data[mid], target) < 0) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low
    }
}
