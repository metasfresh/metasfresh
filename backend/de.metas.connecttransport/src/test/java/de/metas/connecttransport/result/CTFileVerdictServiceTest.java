package de.metas.connecttransport.result;

import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.model.I_CT_Tour;
import org.junit.jupiter.api.Assumptions;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class CTFileVerdictServiceTest
{
	private static final String HEADER = "\"NR\";\"ORDER_KEY\";\"TOUR_REF\";\"EVENT_TYPE\"\r\n";

	private CTFileVerdictService service;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		service = new CTFileVerdictService(new CTTourRepository());
	}

	@Test
	public void ownFormatWithoutPlanning_isOwn()
	{
		// no planning / tour exists for this key: the format alone decides
		final byte[] csv = csv("\"1\";\"Z_20261201-N-1000101-D-0-12345\";\"T1\";\"order_finished\"");

		assertThat(service.getVerdict("CSV", "1_order_finished_x_Z_20261201-N-1000101-D-0-12345.csv", csv)).isEqualTo(CTFileVerdict.OWN);
	}

	@Test
	public void ownFormat_pickupSideAndLowerCase_isOwn()
	{
		final byte[] csv = csv("\"1\";\"a_20261201-t-1000101-p-0-12345\";\"\";\"order_finished\"");

		assertThat(service.getVerdict("CSV", "x.csv", csv)).isEqualTo(CTFileVerdict.OWN);
	}

	@Test
	public void oldErpKey_isForeign()
	{
		final byte[] csv = csv("\"1\";\"Z_351-70001-7700001\";\"T1\";\"order_finished\"");

		assertThat(service.getVerdict("CSV", "x.csv", csv)).isEqualTo(CTFileVerdict.FOREIGN);
	}

	@Test
	public void lastmileinfo_isForeign()
	{
		final byte[] csv = "\"DRIVER\";\"LAT\";\"LON\"\r\n\"d\";\"1.0\";\"2.0\"".getBytes(StandardCharsets.ISO_8859_1);

		assertThat(service.getVerdict("CSV", "1_lastmileinfo_driver.csv", csv)).isEqualTo(CTFileVerdict.FOREIGN);
	}

	@Test
	public void lastmileinfoWithAnOwnKeyInTheRealShape_isForeign()
	{
		// the real lastmileinfo file has the full header; even a stop key in it must not make the file ours (it is left in the folder)
		final byte[] csv = ("\"NR\";\"ORDER_KEY\";\"EVENT_TYPE\"\r\n\"1\";\"Z_20261201-N-1000101-D-0-12345\";\"lastmileinfo\"").getBytes(StandardCharsets.ISO_8859_1);

		assertThat(service.getVerdict("CSV", "1_lastmileinfo_driver.csv", csv)).isEqualTo(CTFileVerdict.FOREIGN);
	}

	@Test
	public void lastmileinfoRowsDoNotCount_inAMixedFile()
	{
		final byte[] csv = ("\"NR\";\"ORDER_KEY\";\"EVENT_TYPE\"\r\n\"1\";\"Z_20261201-N-1000101-D-0-12345\";\"lastmileinfo\"\r\n\"2\";\"Z_20261201-N-1000102-D-0-12345\";\"order_finished\"").getBytes(StandardCharsets.ISO_8859_1);

		assertThat(service.getVerdict("CSV", "x.csv", csv)).isEqualTo(CTFileVerdict.OWN);
	}

	@Test
	public void realFixtures()
	{
		final Path dir = Paths.get("../../misc/services/camel/de-metas-camel-externalsystems/de-metas-camel-scriptedadapter/src/test/resources/connecttransport/ct19/CSV");
		Assumptions.assumeTrue(Files.isDirectory(dir), "fixtures not checked out");
		try (Stream<Path> files = Files.list(dir))
		{
			final List<Path> all = files.filter(f -> f.toString().endsWith(".csv")).collect(Collectors.toList());
			assertThat(all).isNotEmpty();
			for (final Path file : all)
			{
				final String name = file.getFileName().toString();
				final boolean foreign = name.contains("lastmileinfo") || name.contains("_Z_351-");
				assertThat(service.getVerdict("CSV", name, Files.readAllBytes(file))).as(name)
						.isEqualTo(foreign ? CTFileVerdict.FOREIGN : CTFileVerdict.OWN);
			}
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	@Test
	public void mixedFile_anyOwnKeyIsOwn()
	{
		final byte[] csv = csv("\"1\";\"Z_351-70001-7700001\";\"\";\"order_finished\"", "\"2\";\"Z_20261201-N-1000101-D-0-12345\";\"\";\"order_finished\"");

		assertThat(service.getVerdict("CSV", "x.csv", csv)).isEqualTo(CTFileVerdict.OWN);
	}

	@Test
	public void garbageOrEmptyCsv_isForeign()
	{
		assertThat(service.getVerdict("CSV", "x.csv", new byte[0])).isEqualTo(CTFileVerdict.FOREIGN);
		assertThat(service.getVerdict("CSV", "x.csv", "\"unterminated".getBytes(StandardCharsets.ISO_8859_1))).isEqualTo(CTFileVerdict.FOREIGN);
	}

	@Test
	public void pdf_byFileName()
	{
		assertThat(service.getVerdict("PDF", "Z_20261217-N-1000104-D-0-12345.pdf", new byte[] { 1 })).isEqualTo(CTFileVerdict.OWN);
		assertThat(service.getVerdict("PDF", "Z_351-70001-7700001.pdf", new byte[] { 1 })).isEqualTo(CTFileVerdict.FOREIGN);
	}

	@Test
	public void zipOfKnownTourRef_isOwn()
	{
		tour("TOUR-A", false);

		assertThat(service.getVerdict("ZIP", "export.zip", zip("\"TOUR_REF\"\r\n\"TOUR-A\""))).isEqualTo(CTFileVerdict.OWN);
	}

	@Test
	public void zipOfKnownTourRef_inactiveTourCountsToo()
	{
		tour("TOUR-OLD", true);

		assertThat(service.getVerdict("ZIP", "export.zip", zip("\"TOUR_REF\"\r\n\"TOUR-OLD\""))).isEqualTo(CTFileVerdict.OWN);
	}

	@Test
	public void zipOfUnknownTourRef_isForeign()
	{
		tour("TOUR-A", false);

		assertThat(service.getVerdict("ZIP", "export.zip", zip("\"TOUR_REF\"\r\n\"OTHER\""))).isEqualTo(CTFileVerdict.FOREIGN);
		assertThat(service.getVerdict("ZIP", "broken.zip", "not a zip".getBytes(StandardCharsets.ISO_8859_1))).isEqualTo(CTFileVerdict.FOREIGN);
	}

	@Test
	public void zipWhoseTourRefsCannotBeLookedUp_isNoVerdict_soThePollerRetries()
	{
		final CTFileVerdictService serviceWithFailingLookup = new CTFileVerdictService(new CTTourRepository()
		{
			@Override
			public boolean isAnyTourRefKnown(final Collection<String> tourRefs)
			{
				throw new IllegalStateException("database not reachable");
			}
		});

		assertThatThrownBy(() -> serviceWithFailingLookup.getVerdict("ZIP", "export.zip", zip("\"TOUR_REF\"\r\n\"TOUR-A\"")))
				.hasMessage("database not reachable");
	}

	@Test
	public void otherFolder_isForeign()
	{
		assertThat(service.getVerdict("JPG", "Z_20261217-N-1000104-D-0-12345.jpg", new byte[] { 1 })).isEqualTo(CTFileVerdict.FOREIGN);
	}

	private static void tour(final String tourRef, final boolean inactive)
	{
		final I_CT_Tour tour = InterfaceWrapperHelper.newInstance(I_CT_Tour.class);
		tour.setM_Tour_Instance_ID(1);
		tour.setTourRef(tourRef);
		tour.setIsActive(!inactive);
		InterfaceWrapperHelper.saveRecord(tour);
	}

	private static byte[] csv(final String... rows)
	{
		return (HEADER + String.join("\r\n", rows)).getBytes(StandardCharsets.ISO_8859_1);
	}

	private static byte[] zip(final String csvContent)
	{
		try (ByteArrayOutputStream out = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(out))
		{
			zip.putNextEntry(new ZipEntry("tour.csv"));
			zip.write(csvContent.getBytes(StandardCharsets.ISO_8859_1));
			zip.closeEntry();
			zip.finish();
			return out.toByteArray();
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}
}
