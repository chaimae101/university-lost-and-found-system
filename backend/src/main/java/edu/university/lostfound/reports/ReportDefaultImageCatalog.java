package edu.university.lostfound.reports;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Resolves the frontend placeholder image key for a report that has no
 * uploaded photo. Keys match the locally bundled default images in
 * {@code frontend/src/lib/photos.ts}. Returning {@code null} means the report
 * has no display image ({@link ReportImageOrigin#NONE}).
 */
@Component
public class ReportDefaultImageCatalog {

    private static final Map<String, String> CATEGORY_KEYS = Map.of(
            "BAGS", "backpack",
            "ELECTRONICS", "headphones",
            "KEYS", "keys",
            "DOCUMENTS", "cardHolder",
            "CLOTHING", "jacket",
            "OTHER", "notebook");

    private static final List<TitleKey> TITLE_KEYS = List.of(
            titleKey("calculator", "calculator"),
            titleKey("water bottle|bottle", "bottle"),
            titleKey("umbrella", "umbrella"),
            titleKey("earbud|airpod|earphone", "earbuds"),
            titleKey("headphone", "headphones"),
            titleKey("usb|flash drive|memory stick|pendrive", "usb"),
            titleKey("calculus|textbook", "textbook"),
            titleKey("notebook", "notebook"),
            titleKey("book|novel|manual", "books"),
            titleKey("wallet|purse", "wallet"),
            titleKey("card holder|student card|id card|bus pass|campus card", "cardHolder"),
            titleKey("hoodie|sweatshirt", "hoodie"),
            titleKey("jacket|denim|coat|clothing|scarf|shirt", "jacket"),
            titleKey("key|keys|keychain", "keys"),
            titleKey("glasses|sunglasses|eyewear|spectacles", "glasses"),
            titleKey("camera", "camera"),
            titleKey("phone|smartphone", "phone"),
            titleKey("backpack|bag|rucksack", "backpack"),
            titleKey("laptop|computer", "laptop"));

    public String keyFor(String title, String categoryCode) {
        if (title != null) {
            for (TitleKey entry : TITLE_KEYS) {
                if (entry.pattern().matcher(title).find()) {
                    return entry.key();
                }
            }
        }
        if (categoryCode == null) {
            return null;
        }
        return CATEGORY_KEYS.get(categoryCode.toUpperCase(Locale.ROOT));
    }

    public ReportImageOrigin originFor(List<ReportImageResponse> uploadedImages, String title, String categoryCode) {
        if (uploadedImages != null && !uploadedImages.isEmpty()) {
            return ReportImageOrigin.USER_UPLOAD;
        }
        return keyFor(title, categoryCode) == null
                ? ReportImageOrigin.NONE
                : ReportImageOrigin.DEFAULT;
    }

    private static TitleKey titleKey(String expression, String key) {
        return new TitleKey(Pattern.compile(expression, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), key);
    }

    private record TitleKey(Pattern pattern, String key) {
    }
}
