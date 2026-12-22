package edu.university.lostfound.claims;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * Versioned claimant declaration shown before a claim is submitted.
 *
 * <p>The wording describes the university lost-and-found service rules; it is
 * not presented as a legally binding contract. The accepted version and text
 * are stored with each claim so later wording changes do not alter history.
 */
@Component
public class ClaimDeclarationCatalog {

    public static final String VERSION = "2026-12-v1";
    public static final String TITLE = "Claimant declaration";

    private static final List<String> PARAGRAPHS = List.of(
            "I declare that the item described in this found-item report belongs to me, and that the information I have provided in this claim is true and accurate to the best of my knowledge.",
            "I understand that I am responsible for the accuracy of the ownership details and evidence I submit. Providing false or misleading information may lead to the claim being rejected and may be referred under the university's student or staff conduct procedures.",
            "I acknowledge that the university will review this claim and that a match suggestion or claim approval does not transfer ownership of the item.",
            "If this claim is approved, I agree to collect the item in person at the arranged handover, to present valid identification when asked, and to follow the collection and safekeeping instructions given by university staff.",
            "I understand that this claim, the details I provided, my typed signature below, and the eventual handover (if any) will be recorded and retained by the university for the administration of the lost and found service.");

    public ClaimDeclarationTemplateResponse current() {
        return new ClaimDeclarationTemplateResponse(VERSION, TITLE, PARAGRAPHS, text());
    }

    public String text() {
        return String.join("\n\n", PARAGRAPHS);
    }
}
