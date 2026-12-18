package de.metas.process;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import de.metas.JsonObjectMapperHolder;
import de.metas.adempiere.model.I_C_Invoice;
import de.metas.process.ProcessExecutionResult.DisplayQRCode;
import de.metas.process.ProcessExecutionResult.ViewOpenTarget;
import de.metas.process.ProcessExecutionResult.WebuiViewToOpen;
import de.metas.report.ReportResultData;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.archive.ArchiveId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.util.Env;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.springframework.core.io.ByteArrayResource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2016 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

public class ProcessExecutionResultTest
{
	private ObjectMapper jsonMapper = null;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		jsonMapper = JsonObjectMapperHolder.newJsonObjectMapper();
	}

	private String toJson(final ProcessExecutionResult result) throws JsonProcessingException
	{
		// System.out.println("json: \n" + json);
		return jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(result);
	}

	private ProcessExecutionResult fromJson(final String json) throws IOException
	{
		// System.out.println("result (from json): " + resultFromJson);
		return jsonMapper.readValue(json, ProcessExecutionResult.class);
	}

	private void assertEqualsAsJson(final ProcessExecutionResult expected, final ProcessExecutionResult actual) throws JsonProcessingException
	{
		Assertions.assertEquals(toJson(expected), toJson(actual));
	}

	private ProcessExecutionResult createTestResult()
	{
		final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(12345));
		result.setRecordToSelectAfterExecution(createDummyTableRecordReference());
		result.setRecreateViewSelectionAfterExecution(true);
		result.markAsError("error summary1");
		result.setReportData(new ByteArrayResource(new byte[] { 1, 2, 3 }), "report.pdf", "application/pdf");
		//
		result.setRecordsToOpen(createDummyTableRecordReferenceList(3), 1234);
		//
		result.setWebuiViewToOpen(WebuiViewToOpen.builder()
				.viewId("123-dummyIncludedViewId")
				.profileId("dummyProfile")
				.target(ViewOpenTarget.IncludedView)
				.build());
		//
		result.setDisplayQRCode(DisplayQRCode.builder()
				.code("some dummy code")
				.build());
		return result;
	}

	private static TableRecordReference createDummyTableRecordReference()
	{
		final I_C_Invoice invoice = InterfaceWrapperHelper.create(Env.getCtx(), I_C_Invoice.class, ITrx.TRXNAME_None);
		InterfaceWrapperHelper.save(invoice);
		return TableRecordReference.of(invoice);
	}

	private static List<TableRecordReference> createDummyTableRecordReferenceList(final int size)
	{
		final List<TableRecordReference> list = new ArrayList<>();
		for (int i = 0; i < size; i++)
		{
			list.add(createDummyTableRecordReference());
		}
		return list;
	}

	@Test
	public void testJsonSerializeDeserialize() throws Exception
	{
		final ProcessExecutionResult result = createTestResult();

		//
		// System.out.println("result: " + result);

		final String json = toJson(result);

		final ProcessExecutionResult resultFromJson = fromJson(json);

		// Compare
		Assertions.assertEquals(result.getPinstanceId(), resultFromJson.getPinstanceId());
		Assertions.assertEquals(result.getRecordToSelectAfterExecution(), resultFromJson.getRecordToSelectAfterExecution());
		Assertions.assertEquals(result.getSummary(), resultFromJson.getSummary());
		Assertions.assertEquals(result.isError(), resultFromJson.isError());
		Assertions.assertEquals(result.isErrorWasReportedToUser(), resultFromJson.isErrorWasReportedToUser());
		Assertions.assertEquals(result.isShowProcessLogs(), resultFromJson.isShowProcessLogs());
		Assertions.assertEquals(result.isRefreshAllAfterExecution(), resultFromJson.isRefreshAllAfterExecution());
		Assertions.assertEquals(result.isRecreateViewSelectionAfterExecution(), resultFromJson.isRecreateViewSelectionAfterExecution());
		//
		Assertions.assertEquals(result.getSingleReportData(), resultFromJson.getSingleReportData());
		Assertions.assertEquals(result.getSingleReportFilename(), resultFromJson.getSingleReportFilename());
		Assertions.assertEquals(result.getSingleReportContentType(), resultFromJson.getSingleReportContentType());
		//
		Assertions.assertEquals(result.getRecordToSelectAfterExecution(), resultFromJson.getRecordToSelectAfterExecution());
		//
		Assertions.assertEquals(result.getRecordsToOpen(), resultFromJson.getRecordsToOpen());
		//
		Assertions.assertEquals(result.getWebuiViewToOpen(), resultFromJson.getWebuiViewToOpen());
		//
		Assertions.assertEquals(result.getDisplayQRCode(), resultFromJson.getDisplayQRCode());
		//
		// Assert.assertEquals(result.get, resultFromJson.get);

		assertEqualsAsJson(result, resultFromJson);
	}

	/** Rebuilding the selection is the stronger request, so it must also answer the plain refresh-all question. */
	@Test
	public void recreatingTheSelectionImpliesRefreshAll()
	{
		final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(1));
		assertThat(result.isRefreshAllAfterExecution()).isFalse();

		result.setRecreateViewSelectionAfterExecution(true);

		assertThat(result.isRefreshAllAfterExecution()).isTrue();
	}

	@Test
	public void test_updateFrom() throws JsonProcessingException
	{
		final ProcessExecutionResult result = createTestResult();

		final ProcessExecutionResult resultCopy = ProcessExecutionResult.newInstanceForADPInstanceId(result.getPinstanceId());
		resultCopy.updateFrom(result);

		assertEqualsAsJson(result, resultCopy);
	}

	private static ImmutableList<ProcessResultFile> downloadFiles()
	{
		return ImmutableList.of(
				ProcessResultFile.builder().filename("a.pdf").contentType("application/pdf").archiveId(ArchiveId.ofRepoId(123)).build(),
				ProcessResultFile.builder().filename("b.zip").contentType("application/zip").tempFilePath("/tmp/b123.zip").build());
	}

	@Nested
	class DownloadFiles
	{
		@Test
		void jsonRoundTrip() throws Exception
		{
			final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(12346));
			result.setDownloadFiles(downloadFiles());

			final ProcessExecutionResult resultFromJson = fromJson(toJson(result));

			assertThat(resultFromJson.getResultFiles()).isEqualTo(result.getResultFiles());
			assertThat(resultFromJson.isDownloadFiles()).isTrue();
			assertThat(toJson(result)).doesNotContain("downloadFiles\" : true");
			assertEqualsAsJson(result, resultFromJson);
		}

		@Test
		void singleReportReadersThrow()
		{
			final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(1));
			result.setDownloadFiles(downloadFiles());

			assertThat(result.isSingleReportDataAvailable()).isFalse();
			assertThatThrownBy(result::getSingleReportData).isInstanceOf(AdempiereException.class);
			assertThatThrownBy(result::getSingleReportDataResource).isInstanceOf(AdempiereException.class);
			assertThatThrownBy(result::getSingleReportFilename).isInstanceOf(AdempiereException.class);
			assertThatThrownBy(result::getSingleReportContentType).isInstanceOf(AdempiereException.class);
		}
	}

	@Test
	public void getDownloadFiles_returnsTheFiles_andThrowsWhenNotADownload()
	{
		final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(1));
		assertThatThrownBy(result::getDownloadFiles).isInstanceOf(AdempiereException.class);

		result.setReportData(new ByteArrayResource(new byte[] { 1 }), "r.pdf", "application/pdf");
		assertThatThrownBy(result::getDownloadFiles).isInstanceOf(AdempiereException.class);

		result.setDownloadFiles(downloadFiles());
		assertThat(result.getDownloadFiles()).isEqualTo(downloadFiles());
	}

	@Test
	public void setReportData_null_meansNoResultFiles_andAnEmptyReportIsStoredAsBefore()
	{
		final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(1));
		result.setReportData(new ByteArrayResource(new byte[] { 1 }), "r.pdf", "application/pdf");
		assertThat(result.getResultFiles()).isNotNull();

		result.setReportData((ReportResultData)null);
		assertThat(result.getResultFiles()).isNull();

		result.setReportData(new ByteArrayResource(new byte[] {}), "e.pdf", "application/pdf");
		assertThat(result.getResultFiles()).isNotNull();
		assertThat(result.isSingleReportDataAvailable()).isTrue();
	}
}
