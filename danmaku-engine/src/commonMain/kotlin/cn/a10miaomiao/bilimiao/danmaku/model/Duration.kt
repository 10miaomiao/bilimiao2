package cn.a10miaomiao.bilimiao.danmaku.model

import kotlin.concurrent.Volatile

class Duration(initialDuration: Long) {

    private var mInitialDuration: Long = initialDuration
    private var factor: Float = 1.0f

    @Volatile
    var value: Long = initialDuration
        private set

    fun setValue(initialDuration: Long) {
        mInitialDuration = initialDuration
        value = (mInitialDuration * factor).toLong()
    }

    fun setFactor(f: Float) {
        if (factor != f) {
            factor = f
            value = (mInitialDuration * f).toLong()
        }
    }

    fun clone(): Duration {
        return Duration(mInitialDuration).also {
            it.factor = this.factor
            it.value = this.value
        }
    }
}
