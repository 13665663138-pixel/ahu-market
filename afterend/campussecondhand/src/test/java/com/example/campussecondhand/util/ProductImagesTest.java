package com.example.campussecondhand.util;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ProductImagesTest {
    @Test void dataUrlHeaderCommaIsPreserved() {
        assertEquals("data:image/jpeg;base64,/9j/test==",ProductImages.first("data:image/jpeg;base64,/9j/test=="));
        assertEquals("data:image/jpeg;base64,/9j/test==",ProductImages.first("data:image/jpeg;base64,/9j/test==,data:image/png;base64,abc"));
    }
    @Test void jsonAndLegacyListsReturnOnlyFirstImage() {
        assertEquals("https://example.invalid/a.png",ProductImages.first("[\"https://example.invalid/a.png\",\"https://example.invalid/b.png\"]"));
        assertEquals("/sample/a.png",ProductImages.first("/sample/a.png,/sample/b.png"));
        assertEquals("",ProductImages.first("[]"));assertEquals("",ProductImages.first(null));
    }
}
