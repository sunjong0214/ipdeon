package com.ipdeon.sizechart.domain;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.ipdeon.wardrobe.domain.Category;

public final class MeasurementDictionary {
    private MeasurementDictionary() {}

    private static final Map<String, String> SPELLING = Map.of(
            "허복지", "허벅지", "허버지", "허벅지", "허외지", "허벅지", "암홈", "암홀", "가승", "가슴");
    private static final Pattern INDEX = Pattern.compile("^(?:[①-⑳]|[0-9]{1,2}[.)번:]?|[a-z][.·])");
    private static final Pattern LENGTH = Pattern.compile(
            "스탠다드|레귤러|베이직|기본형|short|long|standard|regular|middle|medium|쇼트|숏|기본|일반|롱|미니|미디|미들|짧은|짧|긴|(?<![a-z])(?:sh|lo)(?![a-z])");

    public static String compact(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\p{Z}]+", "").replace('∼', '~').replace('–', '-').replace('〜', '~');
    }

    public static String correct(String header) {
        var value = header.replaceAll("[\\r\\n]", "");
        for (var e : SPELLING.entrySet()) value = value.replace(e.getKey(), e.getValue());
        return value.replaceFirst("^(\\d{1,2})(?=허리|가슴|힙|엉덩이|밑단|총길이|앞밑위)", "$1.");
    }

    public static String bare(String header) {
        return INDEX.matcher(compact(correct(header))).replaceFirst("");
    }

    public static List<String> variants(String text) {
        String s = compact(text);
        if (s.contains("짧은부분") || s.contains("긴부분")) return List.of();
        return LENGTH.matcher(s).results().map(m -> switch (m.group()) {
            case "숏", "쇼트", "short", "짧은", "짧", "sh" -> "숏";
            case "롱", "long", "긴", "lo" -> "롱";
            case "미니", "미디", "미들", "middle" -> m.group();
            case "medium" -> "Medium";
            default -> "기본";
        }).toList();
    }

    public static String stripVariants(String s) {
        return LENGTH.matcher(s).replaceAll("").replaceAll("기장버전|버전|version|ver\\.?", "");
    }

    public static List<String> columnVariants(String header) {
        String s = bare(header);
        var keys = variants(s);
        if (keys.isEmpty()) return keys;
        String rest = stripVariants(s).replaceAll("총기장|총길이|총장|총|기장|길이|인심|아웃심|바지|허리|엉덩이|허벅지|밑위|밑단|힙|단면|cm|[()\\[\\]/_·,:|~-]", "");
        if (!rest.isEmpty() || (s.matches("sh|lo") && keys.size() == 1)) return List.of();
        return keys;
    }

    public static List<String> rowVariants(String label) {
        String s = compact(label);
        var keys = variants(s);
        if (keys.size() != 1 || s.matches("sh|lo|medium|\\d+-[가-힣]+")) return List.of();
        String rest = stripVariants(s).replaceAll("\\(\\d+~\\d*\\)|\\(모델착용\\)|/여름$", "").replaceAll("기장|[()\\[\\]/_·,:|-]", "");
        return rest.matches("(?:x?[sml][sl]|[2-9]?x{0,4}[sml]|free|프리|onesize|f|\\d+(?:호|size|사이즈)?)?")
                ? keys : List.of();
    }

    public static String baseSize(String label) {
        if (rowVariants(label).isEmpty()) return label.strip();
        return stripVariants(compact(label)).replace("기장", "")
                .replaceAll("\\(([a-z]+)\\)", "$1").replaceAll("^[/_·,:-]+|[/_·,:-]+$", "")
                .toUpperCase(Locale.ROOT);
    }

    public static String key(String header, Category category) {
        String s = bare(header);
        if (s.contains("둘레") || s.contains("circumference")) return null;
        if (!columnVariants(header).isEmpty()) {
            s = stripVariants(s);
            if (s.matches("[()\\[\\]/_·,:|~-]*")) return "lengthCm";
        }
        s = s.replaceAll("단위|cm|[()\\[\\]/_·,:|~-]", "");
        // 허리 너비(밴딩)와 허리밴딩 자체의 너비를 구분한다.
        if (s.matches(".*(?:밴딩|밴드|고무줄)(?:너비|넓이|폭).*")) return null;
        s = s.replaceAll("밴딩최대|히든밴딩|전체밴딩|뒷밴딩|밴딩|밴드|고무줄", "");
        // 너비(단면)는 너비와 같지만 소매 단면은 소매 길이가 아니다.
        s = s.replaceAll("(너비|넓이|폭|width)단면", "$1");
        // Remove a translated suffix only if both names identify the same supported field.
        if (s.matches("[가-힣]+[a-z]+")) {
            String korean = key(s.replaceAll("[a-z]+$", ""), category);
            String english = key(s.replaceAll("^[가-힣]+", ""), category);
            return korean != null && korean.equals(english) ? korean : null;
        }
        if (s.matches("총|총장|총길이|총기장|기장|길이|length|totallength|바지길이|바지총장|총장기장")) return "lengthCm";
        if (s.matches("밑단|밑단면|밑단단면|밑단너비|밑단넓이|밑단폭|hem|hemwidth")) return "hemWidthCm";
        if (category == Category.TOP) return switch (s) {
            case "어깨", "어깨단면", "어깨길이", "어깨너비", "어깨넓이", "어깨폭", "shoulder", "shoulderwidth" -> "shoulderWidthCm";
            case "가슴", "가슴단면", "가슴폭", "가슴너비", "가슴넓이", "품", "chest", "chestwidth", "bust" -> "chestWidthCm";
            case "소매", "소매길이", "소매기장", "팔길이", "팔기장", "sleeve", "sleevelength", "armlength" -> "sleeveLengthCm";
            case "암홀", "암홀단면", "암홀길이", "진동", "진동단면", "진동길이", "armhole" -> "armholeCm";
            default -> null;
        };
        return switch (s) {
            case "허리", "허리단면", "허리폭", "허리너비", "허리넓이", "waist", "waistwidth" -> "waistWidthCm";
            case "힙", "힙단면", "힙너비", "힙넓이", "힙폭", "엉덩이", "엉덩이단면", "엉덩이너비",
                    "엉덩이넓이", "엉덩이폭", "hip", "hips", "hipwidth" -> "hipWidthCm";
            case "허벅지", "허벅지단면", "허벅지너비", "허벅지넓이", "허벅지폭", "thigh", "thighwidth" -> "thighWidthCm";
            case "밑위", "밑위길이", "밑위너비", "밑위넓이", "바지밑위", "rise", "crotch" -> "riseCm";
            default -> null;
        };
    }
}
