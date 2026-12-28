package com.example

import com.example.domain.model.PolicyCategory
import com.example.domain.model.PolicyCenterCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyCenterTest {

    @Test
    fun `feel look tilt steps are complete and bilingual`() {
        assertEquals(3, PolicyCenterCatalog.feelLookTiltSteps.size)
        PolicyCenterCatalog.feelLookTiltSteps.forEach { step ->
            assertTrue(step.titleEn.isNotBlank() && step.titleAm.isNotBlank())
            assertTrue(step.checkPointsEn.isNotEmpty() && step.checkPointsAm.isNotEmpty())
        }
    }

    @Test
    fun `policy directives cover law protocol merchant and faq with unique ids`() {
        val ids = PolicyCenterCatalog.policyDirectives.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(PolicyCenterCatalog.policyDirectives.any { it.category == PolicyCategory.LAW })
        assertTrue(PolicyCenterCatalog.policyDirectives.any { it.category == PolicyCategory.PROTOCOL })
        assertTrue(PolicyCenterCatalog.policyDirectives.any { it.category == PolicyCategory.MERCHANT })
        assertTrue(PolicyCenterCatalog.policyDirectives.any { it.category == PolicyCategory.FAQ })
    }

    @Test
    fun `awareness quiz questions have valid bilingual options and answer indices`() {
        assertTrue(PolicyCenterCatalog.quizQuestions.size >= 5)
        PolicyCenterCatalog.quizQuestions.forEach { q ->
            assertEquals(q.optionsEn.size, q.optionsAm.size)
            assertTrue(q.correctIndex in q.optionsEn.indices)
            assertTrue(q.explanationEn.isNotBlank() && q.explanationAm.isNotBlank())
        }
    }
}
