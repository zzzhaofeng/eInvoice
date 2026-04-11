package com.zhaofeng.einvoice.core.parser.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;

/**
 * 共享版式快照模型。
 * 用来承接 PDF / OFD 提取出的页面文本、行、token、图形区域和续页标记，
 * 是 LayoutInterpreter 的统一输入。
 */
public final class LayoutSnapshot {

    public List<Page> pages = new ArrayList<>();
    public List<AnchorMatch> anchorMatches = new ArrayList<>();
    public List<String> degradedReasons = new ArrayList<>();
    public List<String> evidenceFlags = new ArrayList<>();

    // 把所有页文本按顺序压平成一份全文，供 profile 识别和文本兜底链使用。
    public String flattenText() {
        return pages.stream()
                .map(page -> page.text)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.joining("\n"));
    }

    public List<String> pageTexts() {
        return pages.stream()
                .map(page -> page.text)
                .toList();
    }

    public static final class Page {
        public int pageNumber;
        public Float width;
        public Float height;
        public Integer rotation;
        public String text;
        public List<Line> lines = new ArrayList<>();
        public List<ImageRegion> images = new ArrayList<>();
        public List<ImageRegion> graphicRegions = new ArrayList<>();
        public List<ImageRegion> qrCandidates = new ArrayList<>();
        public PageMarker pageMarker;
    }

    public static final class Line {
        public String text;
        public float x;
        public float y;
        public float width;
        public float height;
        public Integer orderIndex;
        public List<Token> tokens = new ArrayList<>();
    }

    public static final class Token {
        public String text;
        public float x;
        public float y;
        public float width;
        public float height;
        public String fontName;
        public Float fontSize;
        public Integer orderIndex;

        public float midX() {
            return x + (width / 2.0f);
        }
    }

    public static final class ImageRegion {
        public float x;
        public float y;
        public float width;
        public float height;
        public String kind;
        public String objectId;
        public Integer orderIndex;

        public float area() {
            return Math.max(width, 0.0f) * Math.max(height, 0.0f);
        }

        public float aspectRatio() {
            if (height == 0.0f) {
                return 0.0f;
            }
            return width / height;
        }
    }

    public static final class PageMarker {
        public String rawText;
        public Integer declaredPageNumber;
        public Integer declaredTotalPages;
        public boolean continuationPage;
    }

    public static final class AnchorMatch {
        public String anchorId;
        public int pageNumber;
        public String text;
        public float x;
        public float y;
        public float width;
        public float height;
    }
}

