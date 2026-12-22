package de.metas.connecttransport.rest;

import de.metas.Profiles;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.result.CTEventApplier;
import de.metas.connecttransport.result.CTFileVerdictService;
import de.metas.connecttransport.result.CTPodAttacher;
import de.metas.util.web.MetasfreshRestAPIConstants;
import lombok.NonNull;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * The endpoints the Camel feedback route calls. The request body of {@code fileVerdict} is foreign content: it is neither stored nor logged.
 */
@RestController
@RequestMapping(CTRestController.ENDPOINT)
@Profile(Profiles.PROFILE_App)
public class CTRestController
{
	public static final String ENDPOINT = MetasfreshRestAPIConstants.ENDPOINT_API_V2 + "/connecttransport";

	private final Optional<CTEventApplier> eventApplier;
	private final Optional<CTPodAttacher> podAttacher;
	private final CTNotifier notifier;
	private final CTFileVerdictService verdictService;
	private final CTFetchConfig fetchConfig;

	public CTRestController(
			@NonNull final Optional<CTEventApplier> eventApplier,
			@NonNull final Optional<CTPodAttacher> podAttacher,
			@NonNull final CTNotifier notifier,
			@NonNull final CTFileVerdictService verdictService,
			@NonNull final CTFetchConfig fetchConfig)
	{
		this.eventApplier = eventApplier;
		this.podAttacher = podAttacher;
		this.notifier = notifier;
		this.verdictService = verdictService;
		this.fetchConfig = fetchConfig;
	}

	@PostMapping("/events")
	public void events(@RequestBody @NonNull final JsonCTEventsRequest request)
	{
		final CTEventApplier applier = eventApplier.orElseThrow(() -> notImplemented("events"));
		request.getEvents().forEach(applier::apply);
	}

	@PostMapping("/pod")
	public void pod(@RequestBody @NonNull final JsonCTPodRequest request)
	{
		podAttacher.orElseThrow(() -> notImplemented("pod")).attach(request.getFileName(), request.getContent());
	}

	@PostMapping("/importError")
	public void importError(@RequestBody @NonNull final JsonCTImportError request)
	{
		notifier.notifyFetchFailed(request.getEndpointName(), request.getFileName(), request.getErrorText());
	}

	@PostMapping("/fileVerdict")
	public JsonCTFileVerdictResponse fileVerdict(@RequestBody @NonNull final JsonCTFileVerdictRequest request)
	{
		return new JsonCTFileVerdictResponse(verdictService.getVerdict(request.getFolder(), request.getName(), request.getContent()).name());
	}

	@GetMapping("/fetchConfig")
	public JsonCTFetchConfig fetchConfig()
	{
		return new JsonCTFetchConfig(fetchConfig.getFetchFrom().map(DateTimeFormatter.ISO_INSTANT::format).orElse(null));
	}

	/** Nothing may be acknowledged while the result handling is not there: the file then stays on the server and is retried. */
	private static ResponseStatusException notImplemented(final String endpoint)
	{
		return new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED, "Connect-Transport " + endpoint + " handling is not available");
	}
}
