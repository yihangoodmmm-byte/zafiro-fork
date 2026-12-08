package com.niki914.zafiro.app.ui.content

// 保护：连续换图必须产生新路径；读取失败或无效图片不能覆盖旧头像或残留半文件。
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream

class AgentAvatarFileTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test fun replacementUsesNewPathAndKeepsPreviousImage() {
        val directory = temporaryFolder.newFolder()
        val first = writeAgentAvatar(directory, { byteArrayOf(1).inputStream() }, { true })
        val second = writeAgentAvatar(directory, { byteArrayOf(2).inputStream() }, { true })
        assertNotEquals(first.absolutePath, second.absolutePath)
        assertArrayEquals(byteArrayOf(1), first.readBytes())
        assertArrayEquals(byteArrayOf(2), second.readBytes())
    }

    @Test fun failedCopyPreservesPreviousAvatarAndRemovesPartialFile() {
        val directory = temporaryFolder.newFolder()
        val previous = writeAgentAvatar(directory, { byteArrayOf(1).inputStream() }, { true })
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("read failed")
        }
        assertThrows(IOException::class.java) { writeAgentAvatar(directory, { failing }, { true }) }
        assertEquals(listOf(previous.name), directory.list()!!.toList())
        assertArrayEquals(byteArrayOf(1), previous.readBytes())
    }

    @Test fun unavailableStreamDoesNotLeaveFile() {
        val directory = temporaryFolder.newFolder()
        assertThrows(IOException::class.java) { writeAgentAvatar(directory, { null }, { true }) }
        assertEquals(0, directory.list()!!.size)
    }

    @Test fun invalidOrEmptyImageDoesNotLeaveFile() {
        val directory = temporaryFolder.newFolder()
        assertThrows(IOException::class.java) {
            writeAgentAvatar(directory, { byteArrayOf(1).inputStream() }, { false })
        }
        assertThrows(IOException::class.java) {
            writeAgentAvatar(directory, { byteArrayOf().inputStream() }, { true })
        }
        assertEquals(0, directory.list()!!.size)
    }
}
