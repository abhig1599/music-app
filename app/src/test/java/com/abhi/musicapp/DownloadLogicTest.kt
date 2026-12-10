package com.abhi.musicapp

import com.abhi.musicapp.download.DownloadCenter
import com.abhi.musicapp.download.DownloadJob
import com.abhi.musicapp.download.vttToLrc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadLogicTest {
    @Test fun subtitlesBecomeTimedLyrics() {
        val vtt = """WEBVTT
Kind: captions

00:00:12.500 --> 00:00:15.000
<c>First</c> line

00:00:15.000 --> 00:00:18.000
First line

00:01:02.040 --> 00:01:05.000
Second &amp; third

01:00:00.000 --> 01:00:02.000
Late line
"""
        assertEquals("[00:12.50]First line\n[01:02.04]Second & third\n[60:00.00]Late line\n", vttToLrc(vtt))
        assertNull(vttToLrc("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nonly one\n"))
    }

    @Test fun batchProgress() {
        fun j(s: DownloadJob.Status, p: Float = 0f) = DownloadJob("${s}$p", "", "t", "a", "pl", s, p)
        assertNull(DownloadCenter.overallProgress(emptyList()))
        assertNull(DownloadCenter.overallProgress(listOf(j(DownloadJob.Status.DONE, 1f))))
        assertEquals(0.75f, DownloadCenter.overallProgress(listOf(j(DownloadJob.Status.DONE, 1f), j(DownloadJob.Status.DOWNLOADING, .5f)))!!, 1e-4f)
        assertEquals(0.5f, DownloadCenter.overallProgress(listOf(j(DownloadJob.Status.DONE, 1f), j(DownloadJob.Status.PENDING), j(DownloadJob.Status.FAILED)))!!, 1e-4f)
    }
}
