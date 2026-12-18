package de.metas.impexp.processing.impl;

import de.metas.impexp.processing.IImportProcess;
import de.metas.impexp.processing.ImportOnlyBatching;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_I_BPartner;
import org.compiere.model.I_I_Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link ImportProcessFactory#isImportOnlyBatchingSupported(String)} answers from the registered process class and never creates a process.
 */
public class ImportProcessFactoryTest
{
	private ImportProcessFactory factory;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		factory = new ImportProcessFactory();
	}

	@Test
	void classMarkedImportOnlyBatching_isSupported_withoutCreatingAProcess()
	{
		factory.registerImportProcess(I_I_Product.class, BatchingProcess.class);

		assertThat(factory.isImportOnlyBatchingSupported(I_I_Product.Table_Name)).isTrue();
	}

	@Test
	void unmarkedSubclassOfMarkedClass_isSupported()
	{
		factory.registerImportProcess(I_I_Product.class, SubclassOfBatchingProcess.class);

		assertThat(factory.isImportOnlyBatchingSupported(I_I_Product.Table_Name)).isTrue();
	}

	@Test
	void unmarkedClass_isNotSupported()
	{
		factory.registerImportProcess(I_I_BPartner.class, PlainProcess.class);

		assertThat(factory.isImportOnlyBatchingSupported(I_I_BPartner.Table_Name)).isFalse();
	}

	@Test
	void noProcessRegistered_throws()
	{
		assertThatThrownBy(() -> factory.isImportOnlyBatchingSupported(I_I_Product.Table_Name))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("No import process found");
	}

	/** abstract: instantiating it would fail, so a passing test proves no process was created */
	@ImportOnlyBatching(batchGroupColumnName = I_I_Product.COLUMNNAME_Value)
	public abstract static class BatchingProcess implements IImportProcess<I_I_Product>
	{
	}

	/** not annotated itself: it inherits the batch group column, so it must inherit the marker too */
	public abstract static class SubclassOfBatchingProcess extends BatchingProcess
	{
	}

	public abstract static class PlainProcess implements IImportProcess<I_I_BPartner>
	{
	}
}
