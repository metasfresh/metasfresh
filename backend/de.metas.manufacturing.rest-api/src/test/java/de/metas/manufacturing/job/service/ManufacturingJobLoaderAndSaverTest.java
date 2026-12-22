package de.metas.manufacturing.job.service;

import org.eevolution.api.BOMComponentIssueMethod;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ManufacturingJobLoaderAndSaverTest
{
	@Test
	void manualReceiptIsNotAllowed_whenReceiveAsIssued()
	{
		assertThat(ManufacturingJobLoaderAndSaver.isManualReceiptAllowed(BOMComponentIssueMethod.ReceiveAsIssued.getCode())).isFalse();
	}

	@Test
	void manualReceiptIsAllowed_forEveryOtherIssueMethodAndWhenUnset()
	{
		for (final BOMComponentIssueMethod issueMethod : BOMComponentIssueMethod.values())
		{
			if (issueMethod != BOMComponentIssueMethod.ReceiveAsIssued)
			{
				assertThat(ManufacturingJobLoaderAndSaver.isManualReceiptAllowed(issueMethod.getCode())).as(issueMethod.name()).isTrue();
			}
		}
		assertThat(ManufacturingJobLoaderAndSaver.isManualReceiptAllowed(null)).isTrue();
	}
}
