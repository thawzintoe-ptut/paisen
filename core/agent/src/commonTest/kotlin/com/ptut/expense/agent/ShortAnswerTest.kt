package com.ptut.expense.agent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A yes can delete an expense, so only a sentence that is nothing but a yes is one. */
class ShortAnswerTest {

    @Test
    fun aYesInAnyLanguage() = eachIs(
        ShortAnswer.Yes,
        "yes", "Yes.", "yeah", "OK", "okay", "sure", "yes please", "yes yes",
        "ใช่", "ใช่ครับ", "ตกลง", "โอเคค่ะ",
        "ဟုတ်ကဲ့", "ဟုတ်ကဲ့ပါ", "ဟုတ်တယ်", "အိုကေ",
    )

    @Test
    fun aNoMayGoOn() = eachIs(
        ShortAnswer.No,
        "no", "No, thanks", "nope", "cancel", "keep it", "no don't delete it", "don't", "do not delete it", "no 75",
        "ไม่", "ไม่ใช่ครับ", "ไม่ลบ", "ยกเลิก",
        "မဟုတ်ဘူး", "မဟုတ်ပါဘူး", "ဟင့်အင်း", "မဖျက်နဲ့", "မဖျက်ပါနဲ့", "မလုပ်တော့ဘူး",
    )

    @Test
    fun theVerbIsAYesToItsOwnQuestionOnly() {
        eachIs(ShortAnswer.Delete, "delete", "delete it", "yes delete it", "yes, delete", "ลบเลย", "ဖျက်ပါ", "ဖျက်လိုက်", "ဟုတ်ကဲ့ ဖျက်ပါ")
        eachIs(ShortAnswer.Change, "change it", "yes change it", "แก้เลย", "ပြင်ပါ")
        eachIs(ShortAnswer.Save, "save", "save it", "yes save it", "บันทึกเลย", "သိမ်းပါ")
    }

    @Test
    fun undoAndStop() {
        eachIs(ShortAnswer.Undo, "undo", "Undo that", "take it back", "เลิกทำ", "ပြန်ယူမယ်", "ပြန်ယူပါ")
        eachIs(ShortAnswer.Stop, "stop", "I'm done", "that's all", "thank you", "bye", "พอแล้ว", "ขอบคุณครับ", "ပြီးပြီ", "တော်ပြီ", "ကျေးဇူးပါ")
    }

    @Test
    fun aSentenceThatOnlyHoldsAYesIsNone() = eachIs(
        null,
        "yes I had coffee 60", "yesterday", "okay so then he said", "delete the taxi", "delete it from the list tomorrow", "stop at the shop 50", "bus stop 20",
        "coffee 60", "", "...", "ဟုတ်ကဲ့ ကော်ဖီ ၆၀", "ဖျက်ဆေး ၅၀", "ใช่ไหม", "nothing", "note", "nose spray 90",
    )

    @Test
    fun aNoSaysWhatItShouldHaveBeen() {
        for ((said, left) in listOf(
            "no, 70" to "70",
            "No 70 baht" to "70 baht",
            "no. 1,250.50" to "1,250.50",
            "no no it's 70" to "it's 70",
            "nope, taxi 85" to "taxi 85",
            "ไม่ใช่ 70 บาท" to "70 บาท",
            "ไม่ใช่ครับ 70" to "70",
            "ไม่ ๗๐" to "๗๐",
            "မဟုတ်ဘူး ၇၀" to "၇၀",
            "မဟုတ်ပါဘူး၊ ၇၀" to "၇၀",
        )) {
            assertEquals(left, ShortAnswer.afterNo(said), said)
        }
    }

    @Test
    fun aRefusalCorrectsNothing() {
        for (said in listOf("no", "No.", "no, don't", "cancel 70", "don't save it 70", "no, don't save 70", "ไม่", "ไม่ใช่ครับ", "ไม่บันทึก", "ไม่เอา 70", "မဟုတ်ဘူး", "မသိမ်းနဲ့ ၇၀", "nose spray 90", "70", "yes 70")) {
            assertNull(ShortAnswer.afterNo(said), said)
        }
    }

    private fun eachIs(answer: ShortAnswer?, vararg all: String) = all.forEach { assertEquals(answer, ShortAnswer.of(it), it) }
}
