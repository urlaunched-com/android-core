package com.urlaunched.android.ktlintrules

import com.pinterest.ktlint.rule.engine.api.Code
import com.pinterest.ktlint.rule.engine.api.KtLintRuleEngine
import com.pinterest.ktlint.rule.engine.core.api.AutocorrectDecision
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RulesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val engine = KtLintRuleEngine(ruleProviders = RuleSetProvider().getRuleProviders())

    @Test
    fun `every rule names its maintainer and its repository`() {
        RuleSetProvider().getRuleProviders().map { it.createNewRuleInstance() }.forEach { rule ->
            assertEquals("Urlaunched", rule.about.maintainer)
            assertEquals("https://github.com/urlaunched-com/android-core", rule.about.repositoryUrl)
        }
    }

    @Test
    fun `preview has to be private`() {
        val rule = "ktlintrules:composable-access-modifier-rule"

        assertEquals(listOf(rule), lint("@Preview @Composable fun ItemPreview(modifier: Modifier) {}"))
        assertEquals(listOf(rule), lint("@Preview @Composable internal fun ItemPreview(modifier: Modifier) {}"))
        assertEquals(emptyList<String>(), lint("@Preview @Composable private fun ItemPreview(modifier: Modifier) {}"))
    }

    @Test
    fun `composable of a feature is not public`() {
        val rule = "ktlintrules:composable-access-modifier-rule"
        val code = "package app.features.items\n@Composable %s fun %s(modifier: Modifier) {}"

        assertEquals(listOf(rule), lint(code.format("public", "Item")))
        assertEquals(emptyList<String>(), lint(code.format("internal", "Item")))
        assertEquals(emptyList<String>(), lint(code.format("public", "ItemScreen")))
    }

    @Test
    fun `composable has a modifier`() {
        assertEquals(
            listOf("ktlintrules:composable-modifier-missing-rule"),
            lint("@Composable fun Item() {}")
        )
    }

    @Test
    fun `values are not hardcoded in a composable`() {
        assertEquals(
            listOf("ktlintrules:forbidenhardcodevalues"),
            lint("@Composable fun Item(modifier: Modifier) { Text(\"title\") }")
        )
    }

    @Test
    fun `classes of data are not public`() {
        assertEquals(
            listOf("ktlintrules:data-access-modifier-rule"),
            lint("package app.items.data\nclass ItemRepositoryImpl")
        )
    }

    @Test
    fun `localization resources have an alias`() {
        assertEquals(listOf("ktlintrules:localizableresourses"), lint("import app.core.localization.R"))
        assertEquals(emptyList<String>(), lint("import app.core.localization.R as LocalizableResources"))
    }

    @Test
    fun `use case rules`() {
        assertEquals(
            listOf("ktlintrules:usecase-naming-rule"),
            lint("package app.items.domain.usecases\nclass GetItems")
        )
        assertEquals(
            listOf("ktlintrules:usecase-constructor-rule"),
            lint("class ItemsHolder(getItems: GetItemsUseCase)")
        )
        assertEquals(
            listOf("ktlintrules:usecase-call-rule"),
            lint("fun load() { getItemsUseCase.invoke() }")
        )
        assertEquals(
            listOf("ktlintrules:notloggablerule"),
            lint("package app.items.domain.usecases\nclass SignInUseCase {\n    operator fun invoke(email: String) = email\n}")
        )
    }

    @Test
    fun `navigation imports of a feature come from common`() {
        val expected = listOf(
            "import com.urlaunched.android.common.navigation.bottomSheet",
            "import com.urlaunched.android.common.navigation.bottomSheet",
            "import com.urlaunched.android.common.navigation.composable"
        )

        assertEquals(
            expected,
            formatImports(
                module = "items",
                "com.google.accompanist.navigation.material.bottomSheet",
                "androidx.compose.material.navigation.bottomSheet",
                "androidx.navigation.compose.composable"
            )
        )
    }

    @Test
    fun `navigation imports of the app module come from AndroidX`() {
        assertEquals(
            listOf(
                "import androidx.compose.material.navigation.bottomSheet",
                "import androidx.navigation.compose.composable"
            ),
            formatImports(
                module = "app",
                "com.urlaunched.android.common.navigation.bottomSheet",
                "com.urlaunched.android.common.navigation.composable"
            )
        )
    }

    private fun lint(code: String): List<String> = buildList {
        engine.lint(Code.fromSnippet(code)) { add(it.ruleId.value) }
    }

    private fun formatImports(module: String, vararg imports: String): List<String> {
        val file = folder.newFolder(module, "src", "main", "java").resolve("Graph.kt")
        file.writeText(imports.joinToString("\n") { "import $it" })

        return engine.format(Code.fromFile(file)) { AutocorrectDecision.ALLOW_AUTOCORRECT }.lines()
    }
}