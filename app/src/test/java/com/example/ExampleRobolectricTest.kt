package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("مُعلِّم Pro", appName)
  }

  @Test
  fun hybridAiEngine_parsesReferenceAnswerKeyAndComparisonGradingJson() {
    val refJson = """
        {
          "items": [
            {
              "questionNumber": 1,
              "questionSummary": "احسب سرعة الجسم",
              "officialAnswer": "v = 10 m/s",
              "rubric": "القانون 2 + الناتج 3",
              "maxPoints": 5.0
            }
          ]
        }
    """.trimIndent()
    val parsedRef = com.example.core.HybridAiEngine.parseReferenceAnswerKeyJson(refJson, 20.0)
    assertEquals(1, parsedRef.size)
    assertEquals("v = 10 m/s", parsedRef.first().officialAnswer)
    assertEquals(5.0, parsedRef.first().maxPoints, 0.01)

    val compJson = """
        {
          "fullExtractedText": "س1: v = 10 m/s\nس2: غير مجاب",
          "overallConfidencePercent": 91,
          "totalSuggestedScore": 5.0,
          "missingAnswersSummary": "س2 مفقود",
          "errorHighlights": "لا يوجد خطأ في س1",
          "items": [
            {
              "questionNumber": 1,
              "extractedAnswer": "v = 10 m/s",
              "officialAnswerSummary": "v = 10 m/s",
              "matchStatus": "CORRECT",
              "suggestedPoints": 5.0,
              "maxPoints": 5.0,
              "confidencePercent": 95,
              "feedback": "إجابة مطابقة تماماً",
              "needsTeacherReview": false
            },
            {
              "questionNumber": 2,
              "extractedAnswer": "",
              "officialAnswerSummary": "الطاقة الحركية = 20 J",
              "matchStatus": "MISSING",
              "suggestedPoints": 0.0,
              "maxPoints": 5.0,
              "confidencePercent": 88,
              "feedback": "لم يُجب الطالب",
              "needsTeacherReview": true
            }
          ]
        }
    """.trimIndent()
    val gradeRes = com.example.core.HybridAiEngine.parseComparisonGradingJson(compJson, "", 10.0)
    assertEquals(5.0, gradeRes.totalSuggestedScore, 0.01)
    assertEquals(2, gradeRes.items.size)
    assertEquals("CORRECT", gradeRes.items[0].matchStatus)
    assertEquals("MISSING", gradeRes.items[1].matchStatus)
    assertEquals("الطاقة الحركية = 20 J", gradeRes.items[1].officialAnswerSummary)
  }
}
