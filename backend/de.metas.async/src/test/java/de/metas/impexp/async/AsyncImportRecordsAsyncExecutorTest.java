package de.metas.impexp.async;

import de.metas.async.api.IWorkpackageParamDAO;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.impexp.AsyncImportRecordsResponse;
import de.metas.impexp.ImportRecordsAsyncExecutor;
import de.metas.impexp.ImportRecordsRequest;
import de.metas.util.Services;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.api.IParams;
import org.compiere.model.I_I_Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.assertj.core.api.Assertions.assertThat;

class AsyncImportRecordsAsyncExecutorTest
{
	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
	}

	/**
	 * The import process can tell the work package apart from a synchronous import with the same request only by this marker.
	 */
	@Test
	void schedule_storesTheRequest_andMarksTheWorkPackage()
	{
		final ImportRecordsRequest request = ImportRecordsRequest.builder()
				.importTableName(I_I_Product.Table_Name)
				.clientId(ClientId.METASFRESH)
				.build();

		final AsyncImportRecordsResponse response = new AsyncImportRecordsAsyncExecutor().schedule(request);

		final I_C_Queue_WorkPackage workPackage = load(response.getWorkpackageId(), I_C_Queue_WorkPackage.class);
		final IParams params = Services.get(IWorkpackageParamDAO.class).retrieveWorkpackageParams(workPackage);
		assertThat(params.getParameterAsBool(ImportRecordsAsyncExecutor.PARAM_IsAsyncImportWorkpackage)).isTrue();
		final ImportRecordsRequest storedRequest = ImportRecordsRequest.ofParams(params);
		assertThat(storedRequest.getImportTableName()).isEqualTo(I_I_Product.Table_Name);
		assertThat(storedRequest.getClientId()).isEqualTo(ClientId.METASFRESH);
		assertThat(storedRequest.getLimit()).isEqualTo(request.getLimit());
	}
}
