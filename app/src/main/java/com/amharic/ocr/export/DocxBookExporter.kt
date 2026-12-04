package com.amharic.ocr.export

import android.content.Context
import android.graphics.BitmapFactory
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.BlockRole
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.EmbeddedFigureBlock
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.StrokeWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Layer 3A: Native OpenXML Word (`.docx`) Book Builder & Exporter
 *
 * Generates a standards-compliant ECMA-376 `.docx` archive directly on Android without Apache POI
 * Dalvik bloat or XMLBeans reflection crashes.
 *
 * Supported Word layout & Amharic typography features:
 * - Page geometry & detected margins (`w:pgSz`, `w:pgMar`) per page section
 * - Single-column and multi-column (`w:cols w:num="2"`) layout reconstruction
 * - Matched Amharic font declarations (`Abyssinica SIL`, `Noto Serif Ethiopic`, `Noto Sans Ethiopic`)
 *   with Windows/Office fallback font table (`Nyala`, `Ebrima`) AND optional embedded `.ttf` font streams
 *   inside `word/fonts/` (`w:embedRegular`, `w:embedBold`) so Word renders identical Ge'ez fidels offline
 * - Heading styles (`Title`, `Heading1`, `Heading2`, `Caption`), stroke weights (`w:b`), half-point font
 *   sizes (`w:sz`, `w:szCs`), paragraph alignment (`left`, `center`, `right`, `both`), first-line indents,
 *   and proportional line spacing (`w:spacing`)
 * - Embedded cropped book illustrations (`wp:inline` / `a:blip` relationships in `word/media/`)
 * - Exact page breaks matching the scanned book
 */
class DocxBookExporter(private val context: Context) {

    companion object {
        // Standard A4 in twips (1 pt = 20 twips; 595.28 pt = 11906 twips, 841.89 pt = 16838 twips)
        private const val PAGE_WIDTH_TWIPS = 11906
        private const val PAGE_HEIGHT_TWIPS = 16838
        private const val EMU_PER_TWIP = 635L
    }

    private data class MediaAttachment(
        val relId: String,
        val zipPath: String,
        val mediaFileName: String,
        val sourceFile: File,
        val widthEmu: Long,
        val heightEmu: Long
    )

    private data class EmbeddedFontAttachment(
        val relId: String,
        val assetPath: String,
        val zipFileName: String,
        val fontKeyGuid: String
    )

    suspend fun exportBookToDocx(
        bookTitle: String,
        pages: List<PageLayoutDocument>,
        outputFile: File,
        embedTrueTypeFonts: Boolean = true,
        onPageProgress: ((Int, Int) -> Unit)? = null
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()

        // Collect all embedded figure attachments across pages so we can register relationships cleanly
        val mediaAttachments = mutableListOf<MediaAttachment>()
        val figureRelMap = mutableMapOf<String, MediaAttachment>()
        var nextRelIndex = 10

        for (page in pages) {
            val contentWidthTwips = (PAGE_WIDTH_TWIPS * (1f - page.margins.left - page.margins.right))
                .roundToInt().coerceAtLeast(3600)

            for (fig in page.figures) {
                val src = File(fig.croppedImagePath)
                if (!src.exists()) continue

                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(src.absolutePath, opts)
                val aspect = if (opts.outWidth > 0 && opts.outHeight > 0) {
                    opts.outHeight.toFloat() / opts.outWidth.toFloat()
                } else {
                    0.65f
                }

                val targetWidthTwips = (fig.bbox.width * PAGE_WIDTH_TWIPS)
                    .roundToInt()
                    .coerceIn(1440, contentWidthTwips)
                val targetHeightTwips = (targetWidthTwips * aspect)
                    .roundToInt()
                    .coerceIn(720, (PAGE_HEIGHT_TWIPS * 0.65f).roundToInt())

                val relId = "rIdImg${nextRelIndex++}"
                val mediaName = "image_${mediaAttachments.size + 1}.jpg"
                val attachment = MediaAttachment(
                    relId = relId,
                    zipPath = "word/media/$mediaName",
                    mediaFileName = mediaName,
                    sourceFile = src,
                    widthEmu = targetWidthTwips * EMU_PER_TWIP,
                    heightEmu = targetHeightTwips * EMU_PER_TWIP
                )
                mediaAttachments.add(attachment)
                figureRelMap[fig.id] = attachment
            }
        }

        // Prepare embedded TrueType font attachments for fontTable.xml.rels
        val fontAttachments = if (embedTrueTypeFonts) {
            listOf(
                EmbeddedFontAttachment(
                    relId = "rFontAbyssinicaReg",
                    assetPath = AmharicFontFamily.ABYSSINICA_SIL.regularAssetPath,
                    zipFileName = "AbyssinicaSIL-Regular.ttf",
                    fontKeyGuid = "{4A19C821-72B4-4F0E-9A11-100000000001}"
                ),
                EmbeddedFontAttachment(
                    relId = "rFontNotoSerifReg",
                    assetPath = AmharicFontFamily.NOTO_SERIF_ETHIOPIC.regularAssetPath,
                    zipFileName = "NotoSerifEthiopic-Regular.ttf",
                    fontKeyGuid = "{4A19C821-72B4-4F0E-9A11-100000000002}"
                ),
                EmbeddedFontAttachment(
                    relId = "rFontNotoSerifBold",
                    assetPath = AmharicFontFamily.NOTO_SERIF_ETHIOPIC.boldAssetPath,
                    zipFileName = "NotoSerifEthiopic-Bold.ttf",
                    fontKeyGuid = "{4A19C821-72B4-4F0E-9A11-100000000003}"
                ),
                EmbeddedFontAttachment(
                    relId = "rFontNotoSansReg",
                    assetPath = AmharicFontFamily.NOTO_SANS_ETHIOPIC.regularAssetPath,
                    zipFileName = "NotoSansEthiopic-Regular.ttf",
                    fontKeyGuid = "{4A19C821-72B4-4F0E-9A11-100000000004}"
                ),
                EmbeddedFontAttachment(
                    relId = "rFontNotoSansBold",
                    assetPath = AmharicFontFamily.NOTO_SANS_ETHIOPIC.boldAssetPath,
                    zipFileName = "NotoSansEthiopic-Bold.ttf",
                    fontKeyGuid = "{4A19C821-72B4-4F0E-9A11-100000000005}"
                )
            )
        } else {
            emptyList()
        }

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zip ->
            writeUtf8Entry(zip, "[Content_Types].xml", buildContentTypesXml(embedTrueTypeFonts))
            writeUtf8Entry(zip, "_rels/.rels", buildRootRelsXml())
            writeUtf8Entry(zip, "docProps/core.xml", buildCorePropsXml(bookTitle))
            writeUtf8Entry(zip, "docProps/app.xml", buildAppPropsXml(pages.size))
            writeUtf8Entry(zip, "word/_rels/document.xml.rels", buildDocumentRelsXml(mediaAttachments))
            writeUtf8Entry(zip, "word/styles.xml", buildStylesXml(pages.firstOrNull()))
            writeUtf8Entry(zip, "word/settings.xml", buildSettingsXml())
            writeUtf8Entry(zip, "word/fontTable.xml", buildFontTableXml(embedTrueTypeFonts))

            if (embedTrueTypeFonts) {
                writeUtf8Entry(zip, "word/_rels/fontTable.xml.rels", buildFontTableRelsXml(fontAttachments))
                for (fontAtt in fontAttachments) {
                    ensureActive()
                    zip.putNextEntry(ZipEntry("word/fonts/${fontAtt.zipFileName}"))
                    context.assets.open(fontAtt.assetPath).use { input ->
                        // Standard un-obfuscated TrueType embedding (`w:embedRegular` without obfuscation flag)
                        input.copyTo(zip, bufferSize = 32 * 1024)
                    }
                    zip.closeEntry()
                }
            }

            // Write media images
            for (media in mediaAttachments) {
                ensureActive()
                zip.putNextEntry(ZipEntry(media.zipPath))
                FileInputStream(media.sourceFile).use { input ->
                    input.copyTo(zip, bufferSize = 32 * 1024)
                }
                zip.closeEntry()
            }

            // Stream word/document.xml page by page so 300-page books keep minimal string memory
            zip.putNextEntry(ZipEntry("word/document.xml"))
            val writer = zip.writer(StandardCharsets.UTF_8)
            writer.write(DOCUMENT_XML_HEADER)

            if (pages.isEmpty()) {
                writer.write("<w:p><w:r><w:t></w:t></w:r></w:p>")
                writer.write(buildSectionPropertiesXml(PageLayoutDocument(0, 1000, 1400), isFinalSection = true))
            } else {
                pages.forEachIndexed { idx, page ->
                    ensureActive()
                    onPageProgress?.invoke(idx + 1, pages.size)
                    val isLastPage = idx == pages.lastIndex
                    writePageXml(writer, page, figureRelMap, idx + 1, isLastPage)
                }
            }

            writer.write("</w:body></w:document>")
            writer.flush()
            zip.closeEntry()
        }

        outputFile
    }

    private fun writePageXml(
        writer: java.io.Writer,
        page: PageLayoutDocument,
        figureRelMap: Map<String, MediaAttachment>,
        docPrCounterBase: Int,
        isLastPage: Boolean
    ) {
        // Interleave text blocks and embedded figures in vertical reading order per column
        sealed class PageItem(val top: Float, val col: Int) {
            class Text(val block: DocumentTextBlock) : PageItem(block.bbox.top, block.columnIndex)
            class Figure(val fig: EmbeddedFigureBlock) : PageItem(fig.bbox.top, fig.columnIndex)
        }

        val items = buildList {
            page.textBlocks.sortedBy { it.readingOrder }.forEach { add(PageItem.Text(it)) }
            page.figures.forEach { add(PageItem.Figure(it)) }
        }.sortedWith(compareBy<PageItem>({ it.col }, { it.top }))

        if (items.isEmpty()) {
            writer.write("<w:p><w:r><w:t></w:t></w:r></w:p>")
        } else {
            var drawingId = docPrCounterBase * 100
            for (item in items) {
                when (item) {
                    is PageItem.Text -> {
                        writer.write(buildParagraphXml(page, item.block))
                    }
                    is PageItem.Figure -> {
                        val att = figureRelMap[item.fig.id]
                        if (att != null) {
                            writer.write(buildFigureParagraphXml(att, ++drawingId, item.fig.captionText))
                        }
                    }
                }
            }
        }

        // Attach section properties (`w:sectPr`) per page so multi-column pages, single-column pages,
        // and page-specific margins reproduce the original book page-for-page!
        if (isLastPage) {
            writer.write(buildSectionPropertiesXml(page, isFinalSection = true))
        } else {
            writer.write("<w:p><w:pPr>")
            writer.write(buildSectionPropertiesXml(page, isFinalSection = false))
            writer.write("</w:pPr></w:p>")
        }
    }

    private fun buildParagraphXml(page: PageLayoutDocument, block: DocumentTextBlock): String {
        val style = page.effectiveBlockStyle(block)
        val alignment = page.effectiveBlockAlignment(block)

        val pStyleId = when (block.role) {
            BlockRole.TITLE -> "Title"
            BlockRole.HEADING_1 -> "Heading1"
            BlockRole.HEADING_2 -> "Heading2"
            BlockRole.CAPTION -> "Caption"
            BlockRole.HEADER_FOOTER -> "HeaderFooter"
            BlockRole.BODY -> "Normal"
        }

        val beforeTwips = (block.spaceBeforePt * 20f).roundToInt().coerceIn(0, 720)
        val afterTwips = (block.spaceAfterPt * 20f).roundToInt().coerceIn(0, 720)
        // Word proportional line spacing: 240 = single (1.0x)
        val lineTwips = (style.lineSpacingMultiplier * 240f).roundToInt().coerceIn(240, 560)
        val firstLineTwips = if (block.firstLineIndentRatio > 0.01f) {
            val colSpanTwips = (PAGE_WIDTH_TWIPS * (1f - page.margins.left - page.margins.right)) / max(1, page.columnCount)
            (block.firstLineIndentRatio * colSpanTwips).roundToInt().coerceIn(120, 1440)
        } else {
            0
        }

        // Half-points for w:sz / w:szCs (e.g. 12pt -> 24)
        val halfPtSize = (style.estimatedFontSizePt * 2f).roundToInt().coerceIn(14, 96)
        val isBold = style.strokeWeight == StrokeWeight.BOLD
        val fontName = style.fontFamily.docxFontName

        val sb = StringBuilder()
        sb.append("<w:p>")
        sb.append("<w:pPr>")
        sb.append("<w:pStyle w:val=\"$pStyleId\"/>")
        sb.append("<w:jc w:val=\"${alignment.docxVal}\"/>")
        sb.append("<w:spacing w:before=\"$beforeTwips\" w:after=\"$afterTwips\" w:line=\"$lineTwips\" w:lineRule=\"auto\"/>")
        if (firstLineTwips > 0) {
            sb.append("<w:ind w:firstLine=\"$firstLineTwips\"/>")
        }
        sb.append("</w:pPr>")

        val lines = block.text.split("\n")
        lines.forEachIndexed { lineIdx, lineSegment ->
            if (lineIdx > 0) {
                sb.append("<w:r><w:br/></w:r>")
            }
            sb.append("<w:r>")
            sb.append("<w:rPr>")
            sb.append(
                "<w:rFonts w:ascii=\"${escapeXml(fontName)}\" w:hAnsi=\"${escapeXml(fontName)}\" " +
                    "w:cs=\"${escapeXml(fontName)}\" w:eastAsia=\"${escapeXml(fontName)}\"/>"
            )
            if (isBold) {
                sb.append("<w:b/><w:bCs/>")
            }
            if (block.role == BlockRole.HEADER_FOOTER || block.role == BlockRole.CAPTION) {
                sb.append("<w:color w:val=\"444444\"/>")
            }
            sb.append("<w:sz w:val=\"$halfPtSize\"/>")
            sb.append("<w:szCs w:val=\"$halfPtSize\"/>")
            sb.append("<w:lang w:val=\"am-ET\" w:bidi=\"am-ET\"/>")
            sb.append("</w:rPr>")
            sb.append("<w:t xml:space=\"preserve\">${escapeXml(lineSegment)}</w:t>")
            sb.append("</w:r>")
        }

        sb.append("</w:p>")
        return sb.toString()
    }

    private fun buildFigureParagraphXml(
        att: MediaAttachment,
        docPrId: Int,
        caption: String?
    ): String {
        val sb = StringBuilder()
        sb.append(
            """
            <w:p>
              <w:pPr><w:jc w:val="center"/><w:spacing w:before="120" w:after="120"/></w:pPr>
              <w:r>
                <w:drawing>
                  <wp:inline distT="0" distB="0" distL="0" distR="0">
                    <wp:extent cx="${att.widthEmu}" cy="${att.heightEmu}"/>
                    <wp:docPr id="$docPrId" name="BookFigure_$docPrId"/>
                    <wp:cNvGraphicFramePr>
                      <a:graphicFrameLocks xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" noChangeAspect="1"/>
                    </wp:cNvGraphicFramePr>
                    <a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                      <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                        <pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
                          <pic:nvPicPr>
                            <pic:cNvPr id="$docPrId" name="${att.mediaFileName}"/>
                            <pic:cNvPicPr/>
                          </pic:nvPicPr>
                          <pic:blipFill>
                            <a:blip r:embed="${att.relId}"/>
                            <a:stretch><a:fillRect/></a:stretch>
                          </pic:blipFill>
                          <pic:spPr>
                            <a:xfrm>
                              <a:off x="0" y="0"/>
                              <a:ext cx="${att.widthEmu}" cy="${att.heightEmu}"/>
                            </a:xfrm>
                            <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                          </pic:spPr>
                        </pic:pic>
                      </a:graphicData>
                    </a:graphic>
                  </wp:inline>
                </w:drawing>
              </w:r>
            </w:p>
            """.trimIndent()
        )
        if (!caption.isNullOrBlank()) {
            sb.append(
                "<w:p><w:pPr><w:pStyle w:val=\"Caption\"/><w:jc w:val=\"center\"/></w:pPr>" +
                    "<w:r><w:t>${escapeXml(caption)}</w:t></w:r></w:p>"
            )
        }
        return sb.toString()
    }

    private fun buildSectionPropertiesXml(page: PageLayoutDocument, isFinalSection: Boolean): String {
        val leftTwips = (page.margins.left * PAGE_WIDTH_TWIPS).roundToInt().coerceIn(540, 2400)
        val rightTwips = (page.margins.right * PAGE_WIDTH_TWIPS).roundToInt().coerceIn(540, 2400)
        val topTwips = (page.margins.top * PAGE_HEIGHT_TWIPS).roundToInt().coerceIn(540, 2400)
        val bottomTwips = (page.margins.bottom * PAGE_HEIGHT_TWIPS).roundToInt().coerceIn(540, 2400)
        val colsXml = if (page.columnCount > 1) {
            "<w:cols w:num=\"${page.columnCount}\" w:space=\"420\"/>"
        } else {
            "<w:cols w:space=\"720\"/>"
        }
        val typeXml = if (!isFinalSection) "<w:type w:val=\"nextPage\"/>" else ""

        return """
            <w:sectPr>
              $typeXml
              <w:pgSz w:w="$PAGE_WIDTH_TWIPS" w:h="$PAGE_HEIGHT_TWIPS"/>
              <w:pgMar w:top="$topTwips" w:right="$rightTwips" w:bottom="$bottomTwips" w:left="$leftTwips" w:header="720" w:footer="720" w:gutter="0"/>
              $colsXml
            </w:sectPr>
        """.trimIndent()
    }

    private fun buildContentTypesXml(hasEmbeddedFonts: Boolean): String {
        val fontDefault = if (hasEmbeddedFonts) {
            "<Default Extension=\"ttf\" ContentType=\"application/x-font-ttf\"/>"
        } else {
            ""
        }
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Default Extension="jpg" ContentType="image/jpeg"/>
              <Default Extension="png" ContentType="image/png"/>
              $fontDefault
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
              <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
              <Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>
              <Override PartName="/word/fontTable.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml"/>
              <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
              <Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>
            </Types>
        """.trimIndent()
    }

    private fun buildRootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
          <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
          <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>
        </Relationships>
    """.trimIndent()

    private fun buildDocumentRelsXml(mediaAttachments: List<MediaAttachment>): String {
        val mediaRels = mediaAttachments.joinToString("\n  ") { att ->
            "<Relationship Id=\"${att.relId}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/${att.mediaFileName}\"/>"
        }
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
              <Relationship Id="rIdSettings" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>
              <Relationship Id="rIdFontTable" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/fontTable" Target="fontTable.xml"/>
              $mediaRels
            </Relationships>
        """.trimIndent()
    }

    private fun buildStylesXml(samplePage: PageLayoutDocument?): String {
        val defaultFont = samplePage?.let {
            it.styleOverride.fontFamilyOverride ?: it.dominantFontStyle.fontFamily
        }?.docxFontName ?: AmharicFontFamily.NOTO_SERIF_ETHIOPIC.docxFontName

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:docDefaults>
                <w:rPrDefault>
                  <w:rPr>
                    <w:rFonts w:ascii="${escapeXml(defaultFont)}" w:hAnsi="${escapeXml(defaultFont)}" w:cs="${escapeXml(defaultFont)}"/>
                    <w:sz w:val="23"/>
                    <w:szCs w:val="23"/>
                    <w:lang w:val="am-ET" w:eastAsia="en-US" w:bidi="am-ET"/>
                  </w:rPr>
                </w:rPrDefault>
                <w:pPrDefault>
                  <w:pPr>
                    <w:spacing w:after="120" w:line="288" w:lineRule="auto"/>
                  </w:pPr>
                </w:pPrDefault>
              </w:docDefaults>
              <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
                <w:name w:val="Normal"/>
                <w:qFormat/>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Title">
                <w:name w:val="Title"/>
                <w:basedOn w:val="Normal"/>
                <w:qFormat/>
                <w:pPr><w:jc w:val="center"/><w:spacing w:before="240" w:after="200"/></w:pPr>
                <w:rPr><w:b/><w:bCs/><w:sz w:val="36"/><w:szCs w:val="36"/></w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Heading1">
                <w:name w:val="heading 1"/>
                <w:basedOn w:val="Normal"/>
                <w:qFormat/>
                <w:pPr><w:keepNext/><w:spacing w:before="200" w:after="120"/></w:pPr>
                <w:rPr><w:b/><w:bCs/><w:sz w:val="30"/><w:szCs w:val="30"/></w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Heading2">
                <w:name w:val="heading 2"/>
                <w:basedOn w:val="Normal"/>
                <w:qFormat/>
                <w:pPr><w:keepNext/><w:spacing w:before="160" w:after="80"/></w:pPr>
                <w:rPr><w:b/><w:bCs/><w:sz w:val="26"/><w:szCs w:val="26"/></w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Caption">
                <w:name w:val="caption"/>
                <w:basedOn w:val="Normal"/>
                <w:qFormat/>
                <w:rPr><w:i/><w:sz w:val="19"/><w:szCs w:val="19"/><w:color w:val="555555"/></w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="HeaderFooter">
                <w:name w:val="HeaderFooter"/>
                <w:basedOn w:val="Normal"/>
                <w:rPr><w:sz w:val="18"/><w:szCs w:val="18"/><w:color w:val="666666"/></w:rPr>
              </w:style>
            </w:styles>
        """.trimIndent()
    }

    private fun buildSettingsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:zoom w:percent="100"/>
          <w:embedTrueTypeFonts/>
          <w:compat>
            <w:compatSetting w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"/>
          </w:compat>
        </w:settings>
    """.trimIndent()

    private fun buildFontTableXml(embedFonts: Boolean): String {
        val abyssinicaEmbed = if (embedFonts) {
            "<w:embedRegular r:id=\"rFontAbyssinicaReg\"/>"
        } else ""
        val notoSerifEmbed = if (embedFonts) {
            "<w:embedRegular r:id=\"rFontNotoSerifReg\"/><w:embedBold r:id=\"rFontNotoSerifBold\"/>"
        } else ""
        val notoSansEmbed = if (embedFonts) {
            "<w:embedRegular r:id=\"rFontNotoSansReg\"/><w:embedBold r:id=\"rFontNotoSansBold\"/>"
        } else ""

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:fonts xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                     xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:font w:name="Abyssinica SIL">
                <w:altName w:val="Nyala"/>
                <w:charset w:val="00"/>
                <w:family w:val="roman"/>
                <w:pitch w:val="variable"/>
                $abyssinicaEmbed
              </w:font>
              <w:font w:name="Noto Serif Ethiopic">
                <w:altName w:val="Nyala"/>
                <w:charset w:val="00"/>
                <w:family w:val="roman"/>
                <w:pitch w:val="variable"/>
                $notoSerifEmbed
              </w:font>
              <w:font w:name="Noto Sans Ethiopic">
                <w:altName w:val="Ebrima"/>
                <w:charset w:val="00"/>
                <w:family w:val="swiss"/>
                <w:pitch w:val="variable"/>
                $notoSansEmbed
              </w:font>
            </w:fonts>
        """.trimIndent()
    }

    private fun buildFontTableRelsXml(attachments: List<EmbeddedFontAttachment>): String {
        val rels = attachments.joinToString("\n  ") { att ->
            val type = if (att.zipFileName.contains("Bold")) {
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships/font"
            } else {
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships/font"
            }
            "<Relationship Id=\"${att.relId}\" Type=\"$type\" Target=\"fonts/${att.zipFileName}\"/>"
        }
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              $rels
            </Relationships>
        """.trimIndent()
    }

    private fun buildCorePropsXml(title: String): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
                           xmlns:dc="http://purl.org/dc/elements/1.1/"
                           xmlns:dcterms="http://purl.org/dc/terms/"
                           xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
          <dc:title>${escapeXml(title)}</dc:title>
          <dc:language>am-ET</dc:language>
          <dc:creator>Amharic Book OCR Android</dc:creator>
          <cp:lastModifiedBy>Amharic Book OCR Android</cp:lastModifiedBy>
        </cp:coreProperties>
    """.trimIndent()

    private fun buildAppPropsXml(pageCount: Int): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties">
          <Application>Amharic Book OCR</Application>
          <Pages>${pageCount.coerceAtLeast(1)}</Pages>
        </Properties>
    """.trimIndent()

    private fun writeUtf8Entry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            // Strip illegal XML 1.0 control characters that occasionally appear in noisy OCR
            if (ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private val DOCUMENT_XML_HEADER = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                    xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing">
          <w:body>
    """.trimIndent()
}
