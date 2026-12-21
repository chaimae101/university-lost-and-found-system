package edu.university.lostfound.matches;

public record VisualComparison(
        boolean compared,
        double similarity,
        int comparedImagePairs,
        boolean duplicateUpload) {

    public VisualComparison {
        if (!compared) {
            similarity = 0.0;
            comparedImagePairs = 0;
            duplicateUpload = false;
        } else {
            similarity = Math.max(0.0, Math.min(1.0, similarity));
            comparedImagePairs = Math.max(1, comparedImagePairs);
        }
    }

    public static VisualComparison unavailable() {
        return new VisualComparison(false, 0.0, 0, false);
    }

    public static VisualComparison of(double similarity, int comparedImagePairs) {
        return of(similarity, comparedImagePairs, false);
    }

    public static VisualComparison of(double similarity, int comparedImagePairs, boolean duplicateUpload) {
        return new VisualComparison(true, similarity, comparedImagePairs, duplicateUpload);
    }
}
