package de.metas.connecttransport.rest;

import de.metas.common.externalsystem.connecttransport.JsonCTFileVerdictRequest;
import de.metas.common.externalsystem.connecttransport.JsonCTFileVerdictResponse;
import de.metas.common.externalsystem.connecttransport.JsonCTImportError;
import de.metas.common.externalsystem.connecttransport.JsonCTPodRequest;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.result.CTEventApplier;
import de.metas.connecttransport.result.CTEventApplierImpl;
import de.metas.connecttransport.result.CTFileVerdict;
import de.metas.connecttransport.result.CTFileVerdictService;
import de.metas.connecttransport.result.CTPodAttacher;
import de.metas.JsonObjectMapperHolder;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.stereotype.Service;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class CTRestControllerTest
{
	private CTEventApplier eventApplier;
	private CTPodAttacher podAttacher;
	private CTNotifier notifier;
	private CTFileVerdictService verdictService;
	private CTRestController controller;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		eventApplier = Mockito.mock(CTEventApplier.class);
		podAttacher = Mockito.mock(CTPodAttacher.class);
		notifier = Mockito.mock(CTNotifier.class);
		verdictService = Mockito.mock(CTFileVerdictService.class);
		controller = new CTRestController(eventApplier, podAttacher, notifier, verdictService, new CTFetchConfig(notifier));
	}

	@Test
	public void pod_isHandedToThePodAttacher()
	{
		controller.pod(new JsonCTPodRequest("Z_20261217-N-1000104-D-0-12345.pdf", new byte[] { 1, 2, 3 }));

		verify(podAttacher).attach("Z_20261217-N-1000104-D-0-12345.pdf", new byte[] { 1, 2, 3 });
	}

	@Test
	public void fileVerdict_isAskedFromTheService()
	{
		when(verdictService.getVerdict(any(), any(), any())).thenReturn(CTFileVerdict.OWN);

		final JsonCTFileVerdictResponse response = controller.fileVerdict(new JsonCTFileVerdictRequest("CSV", "x.csv", new byte[] { 9 }));

		assertThat(response.getVerdict()).isEqualTo("OWN");
		verify(verdictService).getVerdict("CSV", "x.csv", new byte[] { 9 });
		verify(eventApplier, never()).apply(any());
	}

	/** POST events */
	@Nested
	class Events
	{
		@Test
		public void areHandedToTheApplier_inOrder()
		{
			final JsonCTEvent first = JsonCTEvent.builder().eventType("order_finished").orderKey("k1").eventTimestamp(1L).build();
			final JsonCTEvent second = JsonCTEvent.builder().eventType("order_cancelled").orderKey("k2").eventTimestamp(2L).build();

			controller.events(new JsonCTEventsRequest(Arrays.asList(first, second)));

			verify(eventApplier).applyAll(Arrays.asList(first, second));
		}

		@Test
		public void theResultHandlingIsASpringBean_soTheEndpointDoesNotAnswer501()
		{
			assertThat(CTEventApplier.class).isAssignableFrom(CTEventApplierImpl.class);
			assertThat(CTEventApplierImpl.class).hasAnnotation(Service.class);
		}

		@Test
		public void aFailingBatch_isNotAcknowledged()
		{
			final JsonCTEvent first = JsonCTEvent.builder().eventType("order_finished").orderKey("k1").eventTimestamp(1L).build();
			final JsonCTEvent second = JsonCTEvent.builder().eventType("order_cancelled").orderKey("k2").eventTimestamp(2L).build();
			Mockito.doThrow(new IllegalStateException("boom")).when(eventApplier).applyAll(Arrays.asList(first, second));

			assertThatThrownBy(() -> controller.events(new JsonCTEventsRequest(Arrays.asList(first, second))))
					.isInstanceOf(IllegalStateException.class);
		}
	}

	/** GET fetchConfig */
	@Nested
	class FetchConfig
	{
		@Test
		public void fromSysconfig()
		{
			Services.get(ISysConfigBL.class).setValue(CTFetchConfig.SYSCONFIG_FetchFrom, "2027-01-18T14:40:00Z", ClientId.SYSTEM, OrgId.ANY);

			assertThat(controller.fetchConfig().getFetchFrom()).isEqualTo("2027-01-18T14:40:00Z");
		}

		@Test
		public void withOffset_isNormalisedToUtc()
		{
			Services.get(ISysConfigBL.class).setValue(CTFetchConfig.SYSCONFIG_FetchFrom, "2027-01-18T15:40:00+01:00", ClientId.SYSTEM, OrgId.ANY);

			assertThat(controller.fetchConfig().getFetchFrom()).isEqualTo("2027-01-18T14:40:00Z");
		}

		@Test
		public void unsetOrInvalid_isNull_soNothingIsFetched()
		{
			assertThat(controller.fetchConfig().getFetchFrom()).isNull();
			verify(notifier, never()).notifyFetchFailed(any(), any(), any()); // unset is a valid "not yet", not an error

			Services.get(ISysConfigBL.class).setValue(CTFetchConfig.SYSCONFIG_FetchFrom, "tomorrow-ish", ClientId.SYSTEM, OrgId.ANY);
			assertThat(controller.fetchConfig().getFetchFrom()).isNull();
			// a set but unreadable value switches the feed off: somebody must be told
			verify(notifier).notifyFetchFailed(eq("Connect-Transport fetch-from"), isNull(), contains(CTFetchConfig.SYSCONFIG_FetchFrom));
		}
	}

	/** POST importError */
	@Nested
	class ImportError
	{
		@Test
		public void notifiesFetchFailed()
		{
			controller.importError(new JsonCTImportError("ct-endpoint", "CSV/x.csv@1-2", "script failed"));

			verify(notifier).notifyFetchFailed("ct-endpoint", "CSV/x.csv@1-2", "script failed");
		}

		@Test
		public void ofAFailedPoll_hasNoFileName() throws Exception
		{
			final JsonCTImportError request = JsonObjectMapperHolder.sharedJsonObjectMapper()
					.readValue("{\"endpointName\":\"ct-endpoint\",\"fileName\":null,\"errorText\":\"Feedback poll failed: Auth fail\"}", JsonCTImportError.class);

			controller.importError(request);

			verify(notifier).notifyFetchFailed("ct-endpoint", null, "Feedback poll failed: Auth fail");
		}
	}
}
