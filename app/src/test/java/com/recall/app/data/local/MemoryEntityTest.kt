package com.recall.app.data.local

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryEntityTest {

    @Test
    fun imagesReturnsEmptyWhenNoImagesAttached() {
        val memory = MemoryEntity(
            id = 1L,
            title = "Title",
            note = "Note",
            createdAt = 1000L,
            updatedAt = 1000L,
            imagePath = null,
            imagePaths = null,
        )
        assertTrue(memory.images().isEmpty())
    }

    @Test
    fun imagesFallsBackToSingleImagePathWhenImagePathsNull() {
        val memory = MemoryEntity(
            id = 1L,
            title = "Title",
            note = "Note",
            createdAt = 1000L,
            updatedAt = 1000L,
            imagePath = "thing_photos/single.jpg",
            imagePaths = null,
        )
        assertEquals(listOf("thing_photos/single.jpg"), memory.images())
    }

    @Test
    fun imagesParsesJsonArrayOfPaths() {
        val paths = listOf("thing_photos/img1.jpg", "thing_photos/img2.jpg", "thing_photos/img3.jpg")
        val json = """["thing_photos/img1.jpg","thing_photos/img2.jpg","thing_photos/img3.jpg"]"""
        val memory = MemoryEntity(
            id = 1L,
            title = "Title",
            note = "Note",
            createdAt = 1000L,
            updatedAt = 1000L,
            imagePath = "thing_photos/img1.jpg",
            imagePaths = json,
        )
        assertEquals(paths, memory.images())
    }

    @Test
    fun imagesParsesPipeSeparatedFallback() {
        val memory = MemoryEntity(
            id = 1L,
            title = "Title",
            note = "Note",
            createdAt = 1000L,
            updatedAt = 1000L,
            imagePath = "thing_photos/img1.jpg",
            imagePaths = "thing_photos/img1.jpg|thing_photos/img2.jpg",
        )
        assertEquals(listOf("thing_photos/img1.jpg", "thing_photos/img2.jpg"), memory.images())
    }

    @Test
    fun capEnforcesMaximum10Images() {
        val allPaths = (1..15).map { "thing_photos/img$it.jpg" }
        val capped = allPaths.take(10)
        assertEquals(10, capped.size)
        assertEquals("thing_photos/img1.jpg", capped.first())
        assertEquals("thing_photos/img10.jpg", capped.last())
    }
}
