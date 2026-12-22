package edu.university.lostfound.claims;

import java.util.List;

public record ClaimDeclarationTemplateResponse(
        String version,
        String title,
        List<String> paragraphs,
        String text) {
}
