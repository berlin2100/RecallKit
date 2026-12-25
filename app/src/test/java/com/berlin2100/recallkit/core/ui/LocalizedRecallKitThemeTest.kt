package com.berlin2100.recallkit.core.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.core.app.ActivityOptionsCompat
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Regression tests for the localized theme's ActivityResultRegistryOwner lookup.
 *
 * The theme replaces LocalContext with a detached configuration context, so it
 * must resolve and provide the Activity's owner from the original context
 * wrapper chain; otherwise rememberLauncherForActivityResult throws while
 * composing Documents or Settings.
 */
class LocalizedRecallKitThemeTest {

    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) = Unit
    }

    private inner class FakeOwnerContext(
        private val wrapped: Context? = null,
    ) : ContextWrapper(null), ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry
            get() = registry

        override fun getBaseContext(): Context? = wrapped
    }

    private class FakeContextWrapper(
        private val wrapped: Context? = null,
    ) : ContextWrapper(null) {
        override fun getBaseContext(): Context? = wrapped
    }

    @Test
    fun returnsOwnerWhenContextItselfIsOwner() {
        val owner = FakeOwnerContext()

        assertSame(owner, owner.findActivityResultRegistryOwner())
    }

    @Test
    fun returnsOwnerFromWrappedBaseContextChain() {
        val owner = FakeOwnerContext()
        val innerWrapper = FakeContextWrapper(owner)
        val outerWrapper = FakeContextWrapper(innerWrapper)

        assertSame(owner, outerWrapper.findActivityResultRegistryOwner())
    }

    @Test
    fun returnsNullWhenWrapperChainHasNoOwner() {
        val leaf = FakeContextWrapper(null)
        val wrapper = FakeContextWrapper(leaf)

        assertNull(wrapper.findActivityResultRegistryOwner())
    }

    @Test
    fun genericLookupHandlesNullStartAndMissingOwner() {
        assertNull(
            findOwnerInWrapperChain(null, ActivityResultRegistryOwner::class.java) { null },
        )
        assertNull(
            findOwnerInWrapperChain("plain", ActivityResultRegistryOwner::class.java) { null },
        )
    }
}
