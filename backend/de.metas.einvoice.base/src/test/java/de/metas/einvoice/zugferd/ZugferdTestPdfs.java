package de.metas.einvoice.zugferd;

import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.apache.pdfbox.pdmodel.graphics.color.PDOutputIntent;
import org.apache.xmpbox.XMPMetadata;
import org.apache.xmpbox.schema.PDFAIdentificationSchema;
import org.apache.xmpbox.xml.XmpSerializer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Test-support builders and readers for PDF/A-3 fixtures that carry a ZUGFeRD / Factur-X attachment.
 */
public final class ZugferdTestPdfs
{
	private ZugferdTestPdfs()
	{
	}

	/**
	 * Builds a minimal but structurally valid PDF/A-3B document in memory using PDFBox.
	 * The PDF contains:
	 * <ul>
	 *   <li>One blank page</li>
	 *   <li>XMP metadata with pdfaid:part=3, pdfaid:conformance=B</li>
	 *   <li>An sRGB ICC profile as OutputIntent (loaded from PDFBox's bundled profile)</li>
	 * </ul>
	 * ZUGFeRDExporterFromA3 2.11.0 does not validate the PDF/A conformance of the input
	 * (ensurePDFIsValid returns true unconditionally) so a structurally complete PDF/A-3
	 * is sufficient to exercise the assembler.
	 */
	public static byte[] buildFixturePdfA3() throws Exception
	{
		try (PDDocument doc = new PDDocument())
		{
			// Add a page with an explicit (empty) Resources dictionary.
			// ZUGFeRDExporterFromA3.removeCidSet() iterates page resources to fix CIDSet entries;
			// without a Resources dict, page.getResources() returns null → NPE at the iteration.
			final PDPage page = new PDPage();
			page.setResources(new PDResources());
			doc.addPage(page);

			// --- XMP metadata with pdfaid:part=3, pdfaid:conformance=B ---
			final XMPMetadata xmp = XMPMetadata.createXMPMetadata();
			// Note: XMPBox 2.0.27 spells this method "PFA" (not "PDFA") — that is the actual API name
			final PDFAIdentificationSchema pdfaId = xmp.createAndAddPFAIdentificationSchema();
			pdfaId.setPart(3);
			pdfaId.setConformance("B");

			final ByteArrayOutputStream xmpOut = new ByteArrayOutputStream();
			new XmpSerializer().serialize(xmp, xmpOut, true);
			final PDMetadata metadata = new PDMetadata(doc);
			metadata.importXMPMetadata(xmpOut.toByteArray());
			doc.getDocumentCatalog().setMetadata(metadata);

			// --- sRGB ICC output intent ---
			// PDFBox bundles sRGB.icc; load it from its classpath location
			final byte[] iccProfile = loadSrgbIccProfile();
			final PDOutputIntent outputIntent = new PDOutputIntent(doc, new ByteArrayInputStream(iccProfile));
			outputIntent.setInfo("sRGB IEC61966-2.1");
			outputIntent.setOutputCondition("sRGB IEC61966-2.1");
			outputIntent.setOutputConditionIdentifier("Custom");
			outputIntent.setRegistryName("");
			doc.getDocumentCatalog().addOutputIntent(outputIntent);

			final ByteArrayOutputStream out = new ByteArrayOutputStream();
			doc.save(out);
			return out.toByteArray();
		}
	}

	/**
	 * Loads the sRGB ICC profile bundled with PDFBox (org/apache/pdfbox/resources/icc/ISOcoated_v2_300_bas.icc
	 * or similar). Throws {@link IllegalStateException} if no candidate resolves, so a resource-path
	 * shift surfaces as a test failure rather than a silently-invalid fixture.
	 */
	private static byte[] loadSrgbIccProfile() throws IOException
	{
		// PDFBox 2.x bundles this sRGB profile used by the preflight module
		final String[] candidates = {
				"org/apache/pdfbox/resources/icc/ISOcoated_v2_300_bas.icc",
				"org/apache/pdfbox/resources/icc/sRGB.icc",
		};
		for (final String path : candidates)
		{
			try (InputStream is = ZugferdTestPdfs.class.getClassLoader().getResourceAsStream(path))
			{
				if (is != null)
				{
					final ByteArrayOutputStream buf = new ByteArrayOutputStream();
					final byte[] tmp = new byte[4096];
					int n;
					while ((n = is.read(tmp)) != -1)
					{
						buf.write(tmp, 0, n);
					}
					return buf.toByteArray();
				}
			}
		}
		throw new IllegalStateException(
				"No sRGB ICC profile found on classpath. Checked: "
						+ Arrays.toString(candidates)
						+ ". Verify PDFBox ICC resources are present — the fixture PDF/A-3 requires a valid ICC output intent.");
	}

	/**
	 * Extracts the UTF-8 content of the {@code factur-x.xml} embedded file from the assembled PDF.
	 * Uses PDFBox's high-level {@link PDComplexFileSpecification} / {@link PDEmbeddedFile} API
	 * to walk the EmbeddedFiles name tree.
	 */
	public static String extractEmbeddedFacturXXml(final byte[] pdfBytes) throws IOException
	{
		try (PDDocument doc = PDDocument.load(pdfBytes))
		{
			final COSDictionary namesDict = (COSDictionary) doc.getDocumentCatalog()
					.getCOSObject()
					.getDictionaryObject(COSName.NAMES);
			if (namesDict == null)
			{
				return "";
			}
			final COSDictionary embeddedFilesDict = (COSDictionary) namesDict.getDictionaryObject(
					COSName.getPDFName("EmbeddedFiles"));
			if (embeddedFilesDict == null)
			{
				return "";
			}
			final COSArray namesArray = (COSArray) embeddedFilesDict.getDictionaryObject(COSName.NAMES);
			if (namesArray == null)
			{
				return "";
			}
			// Pairs: [name, fileSpec, name, fileSpec, ...]
			for (int i = 0; i + 1 < namesArray.size(); i += 2)
			{
				final String name = namesArray.getString(i);
				if (!"factur-x.xml".equalsIgnoreCase(name))
				{
					continue;
				}
				COSBase specBase = namesArray.getObject(i + 1);
				if (specBase instanceof COSObject)
				{
					specBase = ((COSObject) specBase).getObject();
				}
				if (!(specBase instanceof COSDictionary))
				{
					continue;
				}
				final PDComplexFileSpecification spec = new PDComplexFileSpecification((COSDictionary) specBase);
				PDEmbeddedFile ef = spec.getEmbeddedFileUnicode();
				if (ef == null)
				{
					ef = spec.getEmbeddedFile();
				}
				if (ef != null)
				{
					final byte[] content = ef.toByteArray();
					return new String(content, StandardCharsets.UTF_8);
				}
			}
		}
		return "";
	}
}
