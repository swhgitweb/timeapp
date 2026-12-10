package com.focus.mobile.data

/** 401 统一回调：任意请求发现登录失效时回到登录页 */
object AuthBus {
    var onExpired: (() -> Unit)? = null

    fun expire() {
        onExpired?.invoke()
    }
}

/** 把异常转成给用户看的文案，并在登录失效时触发跳转 */
fun Throwable.toUserMessage(): String {
    if (this is ApiException && code == 40100) {
        AuthBus.expire()
        return "登录已过期，请重新登录"
    }
    return message ?: "操作失败"
}
