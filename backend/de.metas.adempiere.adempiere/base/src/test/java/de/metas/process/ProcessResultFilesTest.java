package de.metas.process;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import de.metas.JsonObjectMapperHolder;
import de.metas.report.ReportResultData;
import org.adempiere.archive.ArchiveId;
import org.adempiere.exceptions.AdempiereException;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ProcessResultFilesTest
{
	private static ProcessResultFile archiveFile()
	{
		return ProcessResultFile.builder().filename("a.pdf").contentType("application/pdf").archiveId(ArchiveId.ofRepoId(123)).build();
	}

	private static ProcessResultFile tempFile()
	{
		return ProcessResultFile.builder().filename("b.zip").contentType("application/zip").tempFilePath("/tmp/b123.zip").build();
	}

	@Test
	public void ofDownload_emptyList_throws()
	{
		assertThatThrownBy(() -> ProcessResultFiles.ofDownload(Collections.emptyList())).isInstanceOf(AdempiereException.class);
	}

	@Test
	public void file_bothSources_throws()
	{
		assertThatThrownBy(() -> ProcessResultFile.builder().filename("a.pdf").contentType("application/pdf")
				.archiveId(ArchiveId.ofRepoId(1)).tempFilePath("/tmp/x").build())
				.isInstanceOf(AdempiereException.class);
	}

	@Test
	public void file_noSource_throws()
	{
		assertThatThrownBy(() -> ProcessResultFile.builder().filename("a.pdf").contentType("application/pdf").build())
				.isInstanceOf(AdempiereException.class);
	}

	@Test
	public void ofOpen_hasNoDownloadFiles()
	{
		final ReportResultData data = ReportResultData.builder()
				.reportData(new ByteArrayResource(new byte[] { 1 })).reportFilename("r.pdf").reportContentType("application/pdf").build();
		final ProcessResultFiles files = ProcessResultFiles.ofOpen(data);
		assertThat(files.getDisposition()).isEqualTo(ProcessResultFiles.Disposition.OPEN);
		assertThat(files.getOpenReportOrNull()).isSameAs(data);
		assertThat(files.getDownloadFiles()).isEmpty();
	}

	@Test
	public void ofDownload_keepsFiles()
	{
		final ProcessResultFiles files = ProcessResultFiles.ofDownload(ImmutableList.of(archiveFile(), tempFile()));
		assertThat(files.getDisposition()).isEqualTo(ProcessResultFiles.Disposition.DOWNLOAD);
		assertThat(files.getOpenReportOrNull()).isNull();
		assertThat(files.getDownloadFiles()).containsExactly(archiveFile(), tempFile());
	}

	@Test
	public void jsonRoundTrip() throws Exception
	{
		final ObjectMapper mapper = JsonObjectMapperHolder.newJsonObjectMapper();
		final ProcessResultFiles download = ProcessResultFiles.ofDownload(ImmutableList.of(archiveFile(), tempFile()));
		assertThat(mapper.readValue(mapper.writeValueAsString(download), ProcessResultFiles.class)).isEqualTo(download);
	}

	@Test
	public void json_openWithDownloadFiles_throws()
	{
		final ObjectMapper mapper = JsonObjectMapperHolder.newJsonObjectMapper();
		final String json = "{\"disposition\":\"OPEN\",\"downloadFiles\":[{\"filename\":\"a.pdf\",\"contentType\":\"application/pdf\",\"archiveId\":1}]}";
		assertThatThrownBy(() -> mapper.readValue(json, ProcessResultFiles.class)).hasRootCauseInstanceOf(AdempiereException.class);
	}

	@Test
	public void json_downloadWithReport_throws()
	{
		final ObjectMapper mapper = JsonObjectMapperHolder.newJsonObjectMapper();
		final String json = "{\"disposition\":\"DOWNLOAD\",\"openReport\":{\"reportData\":\"AQ==\",\"reportFilename\":\"r.pdf\",\"reportContentType\":\"application/pdf\"},"
				+ "\"downloadFiles\":[{\"filename\":\"a.pdf\",\"contentType\":\"application/pdf\",\"archiveId\":1}]}";
		assertThatThrownBy(() -> mapper.readValue(json, ProcessResultFiles.class)).hasRootCauseInstanceOf(AdempiereException.class);
	}
}
