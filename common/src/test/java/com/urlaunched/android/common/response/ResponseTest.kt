package com.urlaunched.android.common.response

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ResponseTest {
    private val error = ErrorData(code = 404, message = "Not found")
    private val success: Response<Int> = Response.Success(1)
    private val failure: Response<Int> = Response.Error(error)

    @Test
    fun `onError is called only for an error and returns the same response`() {
        val errors = mutableListOf<ErrorData>()

        assertSame(success, success.onError(errors::add))
        assertSame(failure, failure.onError(errors::add))

        assertEquals(listOf(error), errors)
    }

    @Test
    fun `fold returns the result of the matching branch`() {
        assertEquals("1", success.fold(onSuccess = { it.toString() }, onError = { it.message }))
        assertEquals("Not found", failure.fold(onSuccess = { it.toString() }, onError = { it.message }))
    }
}