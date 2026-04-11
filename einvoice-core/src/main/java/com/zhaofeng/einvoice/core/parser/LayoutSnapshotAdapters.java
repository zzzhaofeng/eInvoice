package com.zhaofeng.einvoice.core.parser;

import java.util.List;

import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;

/**
 * 快照适配器。
 * 负责把新的 LayoutSnapshot 结构适配回旧的 PageSnapshot/PositionedLine 视图，
 * 让 PDF 与 OFD 在迁移过程中可以共用同一套主链逻辑。
 */
final class LayoutSnapshotAdapters {

    private LayoutSnapshotAdapters() {
    }

    // 把共享快照投影成旧接口，尽量减少迁移期各模块的改动面。
    static List<PdfPageLayoutExtractor.PageSnapshot> toPageSnapshots(LayoutSnapshot layoutSnapshot) {
        return layoutSnapshot.pages.stream()
                .map(LayoutSnapshotAdapters::toPageSnapshot)
                .toList();
    }

    private static PdfPageLayoutExtractor.PageSnapshot toPageSnapshot(LayoutSnapshot.Page page) {
        return new PdfPageLayoutExtractor.PageSnapshot(
                page.pageNumber,
                page.text,
                page.lines.stream()
                        .map(LayoutSnapshotAdapters::toPositionedLine)
                        .toList());
    }

    private static PdfPageLayoutExtractor.PositionedLine toPositionedLine(LayoutSnapshot.Line line) {
        return new PdfPageLayoutExtractor.PositionedLine(
                line.text,
                line.x,
                line.y,
                line.width,
                line.height,
                line.tokens.stream()
                        .map(LayoutSnapshotAdapters::toPositionedToken)
                        .toList());
    }

    private static PdfPageLayoutExtractor.PositionedToken toPositionedToken(LayoutSnapshot.Token token) {
        return new PdfPageLayoutExtractor.PositionedToken(
                token.text,
                token.x,
                token.y,
                token.width,
                token.height);
    }
}

