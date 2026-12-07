package de.metas.rest_api.process.impl;

import de.metas.process.PInstanceId;
import de.metas.process.ProcessExecutionResult;
import de.metas.process.ProcessResultFile;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcessRestControllerDownloadGuardTest
{
	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	void downloadResult_isRejected()
	{
		final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(1));
		result.setDownloadFiles(Collections.singletonList(ProcessResultFile.builder()
				.filename("a.pdf")
				.contentType("application/pdf")
				.tempFilePath("/tmp/a.pdf")
				.build()));

		assertThatThrownBy(() -> ProcessRestController.assertNotDownloadFiles(result))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("process returns several files; not supported via this API");
	}

	@Test
	void openResult_isAccepted() throws IOException
	{
		final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(1));
		final File file = File.createTempFile("guardtest", ".pdf");
		file.deleteOnExit();
		result.setReportData(file, "a.pdf");

		assertThatCode(() -> ProcessRestController.assertNotDownloadFiles(result)).doesNotThrowAnyException();
	}

	@Test
	void noFiles_isAccepted()
	{
		final ProcessExecutionResult result = ProcessExecutionResult.newInstanceForADPInstanceId(PInstanceId.ofRepoId(1));

		assertThatCode(() -> ProcessRestController.assertNotDownloadFiles(result)).doesNotThrowAnyException();
	}
}
