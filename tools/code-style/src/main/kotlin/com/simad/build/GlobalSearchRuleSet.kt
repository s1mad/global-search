package com.simad.build

import com.pinterest.ktlint.cli.ruleset.core.api.RuleSetProviderV3
import com.pinterest.ktlint.rule.engine.core.api.AutocorrectDecision
import com.pinterest.ktlint.rule.engine.core.api.ElementType.DIVEQ
import com.pinterest.ktlint.rule.engine.core.api.ElementType.EQ
import com.pinterest.ktlint.rule.engine.core.api.ElementType.MINUSEQ
import com.pinterest.ktlint.rule.engine.core.api.ElementType.MULTEQ
import com.pinterest.ktlint.rule.engine.core.api.ElementType.OPERATION_REFERENCE
import com.pinterest.ktlint.rule.engine.core.api.ElementType.PERCEQ
import com.pinterest.ktlint.rule.engine.core.api.ElementType.PLUSEQ
import com.pinterest.ktlint.rule.engine.core.api.Rule
import com.pinterest.ktlint.rule.engine.core.api.RuleAutocorrectApproveHandler
import com.pinterest.ktlint.rule.engine.core.api.RuleId
import com.pinterest.ktlint.rule.engine.core.api.RuleProvider
import com.pinterest.ktlint.rule.engine.core.api.RuleSetId
import com.pinterest.ktlint.rule.engine.core.api.editorconfig.EditorConfig
import com.pinterest.ktlint.rule.engine.core.api.editorconfig.MAX_LINE_LENGTH_PROPERTY
import com.pinterest.ktlint.rule.engine.core.api.ifAutocorrectAllowed
import com.pinterest.ktlint.rule.engine.core.api.isPartOfComment20
import com.pinterest.ktlint.rule.engine.core.api.isWhiteSpaceWithNewline20
import com.pinterest.ktlint.rule.engine.core.api.upsertWhitespaceAfterMe
import org.jetbrains.kotlin.com.intellij.lang.ASTNode

class GlobalSearchRuleSet : RuleSetProviderV3(RuleSetId("global-search")) {
    override fun getRuleProviders(): Set<RuleProvider> = setOf(RuleProvider(::ValueAfterEqualsRule))
}

private class ValueAfterEqualsRule :
    Rule(
        ruleId = RuleId("global-search:value-after-equals"),
        about = About(),
        usesEditorConfigProperties = setOf(MAX_LINE_LENGTH_PROPERTY),
    ),
    RuleAutocorrectApproveHandler {
    private var maxLineLength = MAX_LINE_LENGTH_PROPERTY.defaultValue

    override fun beforeFirstNode(editorConfig: EditorConfig) {
        maxLineLength = editorConfig[MAX_LINE_LENGTH_PROPERTY]
    }

    override fun beforeVisitChildNodes(
        node: ASTNode,
        emit: (
            offset: Int,
            errorMessage: String,
            canBeAutoCorrected: Boolean,
        ) -> AutocorrectDecision,
    ) {
        if (node.elementType !in assignmentOperators) return
        val operator = node.treeParent.takeIf { it.elementType == OPERATION_REFERENCE } ?: node
        val whitespace = operator.treeNext ?: return
        if (!whitespace.isWhiteSpaceWithNewline20) return
        val value = whitespace.treeNext ?: return
        if (value.isPartOfComment20) return
        if (value.text.startsWith("\"\"\"") && value.textContains('\n')) return

        val text = node.psi.containingFile.text
        val lineStart = text.lastIndexOf('\n', operator.startOffset - 1) + 1
        val lineEnd = text.indexOf('\n', value.startOffset).takeIf { it >= 0 } ?: text.length
        val joinedLength = whitespace.startOffset - lineStart + 1 + lineEnd - value.startOffset
        if (joinedLength > maxLineLength) return

        emit(
            whitespace.startOffset,
            "Keep the value on the same line as the assignment when it fits",
            true,
        ).ifAutocorrectAllowed { operator.upsertWhitespaceAfterMe(" ") }
    }

    private companion object {
        val assignmentOperators = setOf(EQ, PLUSEQ, MINUSEQ, MULTEQ, DIVEQ, PERCEQ)
    }
}
