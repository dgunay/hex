package ly.anoma.hex.pinyin

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinComposerTest {
    private companion object {
        val dictionary by lazy { File("src/main/assets/pinyin/zh.pinyin").bufferedReader().use(PinyinDictionary::read) }
    }
    private var traditional = false
    private fun composer(letters: String) = PinyinComposer(dictionary) { traditional }.apply { letters.forEach { add(it) } }
    private fun first(letters: String) = composer(letters).candidates().first().text
    private fun texts(letters: String, n: Int = 8) = composer(letters).candidates().take(n).map { it.text }

    @Test fun wholeSyllables() {
        assertEquals("你好", first("nihao"))
        assertEquals("中国", first("zhongguo"))
        assertEquals("是", first("shi"))
        assertEquals("我们", first("women"))
    }

    @Test fun shorterWordsFollowTheWholeReading() {
        val t = texts("nihao", 20)
        assertEquals("你好", t[0])
        assertTrue(t.toString(), "你" in t)
        // A word that reads hao's h as an initial alone comes after 你, which ends where ni does.
        val m = texts("nihaoma", 20)
        assertTrue(m.toString(), "你" in m)
        assertTrue(m.toString(), m.indexOf("你") < m.indexOf("你会").let { if (it < 0) Int.MAX_VALUE else it })
    }

    @Test fun severalWordsReadAsOne() {
        assertEquals("我们晚上见", first("womenwanshangjian"))
    }

    @Test fun initialsStandForSyllables() {
        assertTrue(texts("nh").toString(), "你好" in texts("nh"))
        assertTrue(texts("zg").toString(), "中国" in texts("zg"))
        assertTrue(texts("wm").toString(), "我们" in texts("wm"))
        assertEquals("你好", first("nih"))
    }

    @Test fun aLastSyllableBegunStillReads() {
        assertTrue(texts("nihaom").toString(), texts("nihaom").first().startsWith("你好"))
    }

    @Test fun spelledInSyllables() {
        assertEquals("ni'hao", composer("nihao").spelled())
        assertEquals("ni'hao'm", composer("nihaom").spelled())
        assertEquals("xian", composer("xian").spelled())
        assertEquals("zhong'guo", composer("zhongguo").spelled())
    }

    @Test fun lettersNothingReadsAreOfferedAsTyped() {
        val c = composer("iiii").candidates()
        assertEquals("iiii", c.last().text)
        assertTrue(c.last().latin)
    }

    @Test fun aPickLeavesTheRestAndDeleteGivesItBack() {
        val c = composer("nihaoma")
        val nihao = c.candidates().first { it.text == "你好" }
        assertFalse(c.pick(nihao))
        assertEquals("ma", c.typed)
        assertEquals("吗", c.candidates().first().text)
        val back = c.removeLast()
        assertTrue(back is PinyinComposer.Removed.Pick && back.text == "你好")
        assertEquals("nihaoma", c.typed)
        assertEquals(PinyinComposer.Removed.Letter, c.removeLast())
        assertEquals("nihaom", c.typed)
    }

    @Test fun pickingEverythingEndsComposing() {
        val c = composer("nihao")
        assertTrue(c.pick(c.candidates().first()))
        assertFalse(c.composing)
    }

    @Test fun traditionalScript() {
        traditional = true
        assertEquals("為什麼", first("weishenme"))
        assertEquals("頭髮", first("toufa"))
        assertTrue(texts("fa", 20).toString(), "發" in texts("fa", 20) && "髮" in texts("fa", 20))
        traditional = false
        assertEquals("为什么", first("weishenme"))
        assertFalse("髮" in texts("fa", 40))
    }

    @Test fun whatFollows() {
        val next = composer("").following("我们")
        assertTrue(next.toString(), next.isNotEmpty())
        assertTrue(composer("").following("hello").isEmpty())
    }

    @Test fun quickEnough() {
        composer("zhongguorenmin").candidates()
        val start = System.nanoTime()
        repeat(20) { composer("womenwanshangyiqiquchifan").candidates() }
        val ms = (System.nanoTime() - start) / 1e6 / 20
        assertTrue("$ms ms", ms < 50)
    }
}
