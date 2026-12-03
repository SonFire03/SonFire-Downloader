package fr.sonfire.downloader.domain

import fr.sonfire.downloader.media.RedditImages
import org.junit.Assert.*
import org.junit.Test

class RedditImagesTest {
    @Test fun rejectsOtherHosts() {
        assertNull(RedditImages.endpoint("https://reddit.com.evil.example/gallery/abc"))
        assertEquals("https://www.reddit.com/comments/abc.json?raw_json=1&limit=1", RedditImages.endpoint("https://www.reddit.com/gallery/abc"))
    }

    @Test fun galleryUsesOriginalImagesInDeclaredOrder() {
        val body = """[{"data":{"children":[{"data":{"title":"Album","gallery_data":{"items":[{"media_id":"b"},{"media_id":"a"}]},"media_metadata":{"a":{"m":"image/jpeg","s":{"u":"https://i.redd.it/a.jpg"}},"b":{"m":"image/gif","s":{"gif":"https://i.redd.it/b.gif","mp4":"https://i.redd.it/b.mp4"}}}}}]}}]"""
        val items = RedditImages.parse(body)
        assertEquals(2, items.size)
        assertEquals("https://i.redd.it/b.gif", items.first().url)
        assertEquals("image/gif", items.first().mimeType)
        assertEquals("https://i.redd.it/a.jpg", items.last().url)
    }

    @Test fun mp4AnimationIsNotMislabelledAsAGif() {
        val body = """[{"data":{"children":[{"data":{"title":"Animated","gallery_data":{"items":[{"media_id":"a"}]},"media_metadata":{"a":{"m":"image/gif","s":{"mp4":"https://i.redd.it/a.mp4"}}}}}]}}]"""
        val item = RedditImages.parse(body).single()
        assertEquals("video/mp4", item.mimeType)
        assertTrue(item.convertToGif)
        assertEquals("https://i.redd.it/a.mp4", item.url)
    }

    @Test fun detectsRedditVideoMarkedAsGif() {
        val body = """[{"data":{"children":[{"data":{"title":"GIF","secure_media":{"reddit_video":{"is_gif":true,"fallback_url":"https://v.redd.it/abc/DASH_720.mp4"}}}}]}}]"""
        assertTrue(RedditImages.parse(body).single().convertToGif)
    }

    @Test fun rejectsNonMediaAndInvalidSchemes() {
        val body = """[{"data":{"children":[{"data":{"url_overridden_by_dest":"https://example.com/page"}}]}}]"""
        assertTrue(RedditImages.parse(body).isEmpty())
    }
}
