/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.cucumber.stepdefs.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import de.metas.JsonObjectMapperHolder;
import de.metas.common.rest_api.common.JsonTestResponse;
import de.metas.common.rest_api.v2.JsonError;
import de.metas.common.rest_api.v2.JsonErrorItem;
import de.metas.cucumber.CucumberLifeCycleSupport;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.role.AD_Role_StepDefData;
import de.metas.util.StringUtils;
import de.metas.util.collections.CollectionUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_AD_Role;
import org.json.JSONException;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@RequiredArgsConstructor
public class REST_API_StepDef
{
	private String userAuthToken;

	@NonNull private final TestContext testContext;
	@NonNull private final AD_Role_StepDefData roleTable;

	/**
	 * Sends the next requests with the token that is configured for the management endpoints of the app server, instead of a user's API token.
	 * <pre>{@code
	 * Given the management token is used for the REST-API requests
	 * }</pre>
	 */
	@Given("the management token is used for the REST-API requests")
	public void use_management_token()
	{
		userAuthToken = CucumberLifeCycleSupport.MANAGEMENT_TOKEN;
	}

	@Given("the existing user with login {string} receives a random a API token for the existing role with name {string}")
	public void the_existing_user_has_the_authtoken(@NonNull final String userLogin, @NonNull final String roleName)
	{
		userAuthToken = RESTUtil.getAuthToken(userLogin, roleName);
	}

	/**
	 * Identifier-based counterpart of the name-based token step above: resolves a role registered earlier
	 * (e.g. by {@code metasfresh contains AD_Roles including the WebUI role:}) via the {@code AD_Role_StepDefData}
	 * table and mints the auth token from its actual name. This lets a scenario create a role with an
	 * auto-generated (replay-safe) name and still obtain a token for it, since the generated name is never
	 * known to the feature text.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: AD_Role_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the existing user with login 'metasfresh' receives a random a API token for the existing role with identifier 'restrictedRole'
	 * </pre>
	 */
	@Given("the existing user with login {string} receives a random a API token for the existing role with identifier {string}")
	public void the_existing_user_has_the_authtoken_by_role_identifier(@NonNull final String userLogin, @NonNull final String roleIdentifier)
	{
		final I_AD_Role role = roleTable.get(roleIdentifier);
		userAuthToken = RESTUtil.getAuthToken(userLogin, role.getName());
	}

	@When("a {string} request with the below payload is sent to the metasfresh REST-API {string} and fulfills with {string} status code")
	public void metasfresh_rest_api_endpoint_receives_a_request_responds_with_code_for_payload(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String statusCode,
			@NonNull final String payload) throws IOException
	{
		final String payloadResolved = resolveContextVariables(payload);
		testContext.setRequestPayload(payloadResolved);

		performHTTPRequest(
				newAPIRequest()
						.endpointPath(resolveContextVariables(endpointPath))
						.method(verb)
						.expectedStatusCode(Integer.parseInt(statusCode))
						.payload(payloadResolved)
						.build()
		);
	}

	/**
	 * Sends the same request several times at once, each from its own thread, and asserts the HTTP status code of every response.
	 * The requests are released together; the step returns when all of them were answered. The last response is kept in the test context.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When 2 concurrent 'POST' requests with the below payload are sent to the metasfresh REST-API '/api/v2/material/handlingunits/qty' and fulfill with '200' status code
	 *   """
	 *   { "huId": "@M_HU_ID@", "qty": { "qty": 7, "uomCode":"PCE" } }
	 *   """
	 * </pre>
	 */
	@When("{int} concurrent {string} requests with the below payload are sent to the metasfresh REST-API {string} and fulfill with {string} status code")
	public void metasfresh_rest_api_endpoint_receives_concurrent_requests(
			final int numberOfRequests,
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String statusCode,
			@NonNull final String payload) throws Exception
	{
		final String payloadResolved = resolveContextVariables(payload);
		testContext.setRequestPayload(payloadResolved);

		final APIRequest request = newAPIRequest()
				.endpointPath(resolveContextVariables(endpointPath))
				.method(verb)
				.expectedStatusCode(Integer.parseInt(statusCode))
				.payload(payloadResolved)
				.build();

		final CyclicBarrier startTogether = new CyclicBarrier(numberOfRequests);
		final ExecutorService executor = Executors.newFixedThreadPool(numberOfRequests);
		try
		{
			final List<Future<APIResponse>> responses = new ArrayList<>();
			for (int i = 0; i < numberOfRequests; i++)
			{
				responses.add(executor.submit(() -> {
					startTogether.await();
					return RESTUtil.performHTTPRequest(request);
				}));
			}
			for (final Future<APIResponse> response : responses)
			{
				testContext.setApiResponse(response.get());
			}
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	public APIRequest.APIRequestBuilder newAPIRequest()
	{
		return APIRequest.builder()
				.authToken(userAuthToken);
	}

	private String resolveContextVariables(final String string)
	{
		return testContext.resolveVariables(string);
	}

	public void performHTTPRequest(final APIRequest request) throws IOException
	{
		final APIResponse apiResponse = RESTUtil.performHTTPRequest(request)
				.withContent(this::resolveContextVariables);

		testContext.setApiResponse(apiResponse);
	}

	@When("a {string} request is sent to metasfresh REST-API with endpointPath from context and fulfills with {string} status code")
	public void metasfresh_rest_api_endpoint_receives_a_request_from_context_responds_with_code_for_payload(
			@NonNull final String verb,
			@NonNull final String statusCode) throws IOException
	{
		performHTTPRequest(
				newAPIRequest()
						.endpointPath(testContext.getEndpointPath())
						.method(verb)
						.expectedStatusCode(Integer.parseInt(statusCode))
						.additionalHeaders(testContext.getHttpHeaders())
						.build()
		);
	}

	/**
	 * Sends a payload-less request (typically a {@code GET}) to the endpoint path given inline, resolving context
	 * variables in the path, and asserts the HTTP status code — all in a single step. Use for GET endpoints whose
	 * query params are written inline in the path; the previous two-step {@code store REST endpointPath} + {@code
	 * ... with endpointPath from context ...} dance is unnecessary when the path does not need to be reused later.
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * When a 'GET' request is sent to metasfresh REST-API 'api/v2/currencyconversion/newestRates?fromCurrencyCode=EUR' and fulfills with '200' status code
	 * }</pre>
	 */
	@When("a {string} request is sent to metasfresh REST-API {string} and fulfills with {string} status code")
	public void metasfresh_rest_api_endpoint_receives_a_request_responds_with_code(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String statusCode) throws IOException
	{
		performHTTPRequest(
				newAPIRequest()
						.endpointPath(resolveContextVariables(endpointPath))
						.method(verb)
						.expectedStatusCode(Integer.parseInt(statusCode))
						.additionalHeaders(testContext.getHttpHeaders())
						.build()
		);
	}

	@When("the metasfresh REST-API endpoint path {string} receives a {string} request with the payload")
	public void metasfresh_rest_api_endpoint_api_external_ref_receives_get_request_with_the_payload(
			@NonNull final String endpointPath,
			@NonNull final String verb,
			@NonNull final String payload) throws IOException
	{
		final String payloadResolved = resolveContextVariables(payload);
		testContext.setRequestPayload(payloadResolved);

		performHTTPRequest(
				newAPIRequest()
						.endpointPath(endpointPath)
						.method(verb)
						.payload(payloadResolved)
						.build()
		);
	}

	@When("the metasfresh REST-API endpoint path {string} receives a {string} request with the payload from context and responds with {string} status code")
	public void metasfresh_rest_api_endpoint_api_external_ref_receives_get_request_with_the_payload_from_context(
			@NonNull final String endpointPath,
			@NonNull final String verb,
			@NonNull final String statusCode) throws IOException
	{
		performHTTPRequest(
				newAPIRequest()
						.endpointPath(endpointPath)
						.method(verb)
						.payload(testContext.getRequestPayload())
						.expectedStatusCode(Integer.parseInt(statusCode))
						.build()
		);
	}

	@When("the metasfresh REST-API endpoint path {string} receives a {string} request")
	public void metasfresh_rest_api_endpoint_api_external_ref_receives_get_request_without_payload(
			@NonNull final String endpointPath,
			@NonNull final String verb) throws IOException
	{
		performHTTPRequest(
				newAPIRequest()
						.endpointPath(resolveContextVariables(endpointPath))
						.method(verb)
						.build()
		);
	}

	@When("the metasfresh REST-API endpoint path {string} receives a {string} request with the headers from context, expecting status={string}")
	public void metasfresh_rest_api_endpoint_api_external_ref_receives_request_with_additional_headers(
			@NonNull final String endpointPath,
			@NonNull final String verb,
			@NonNull final String status) throws IOException
	{
		performHTTPRequest(
				newAPIRequest()
						.endpointPath(resolveContextVariables(endpointPath))
						.method(verb)
						.additionalHeaders(testContext.getHttpHeaders())
						.expectedStatusCode(Integer.parseInt(status))
						.build()
		);
	}

	@When("a {string} request is sent to metasfresh REST-API with endpointPath and payload from context and fulfills with {string} status code")
	public void metasfresh_rest_api_endpoint_receives_endpointPath_and_request_from_context_responds_with_code_for_payload(
			@NonNull final String verb,
			@NonNull final String statusCode) throws IOException
	{
		performHTTPRequest(
				newAPIRequest()
						.endpointPath(testContext.getEndpointPath())
						.method(verb)
						.expectedStatusCode(Integer.parseInt(statusCode))
						.additionalHeaders(testContext.getHttpHeaders())
						.payload(testContext.getRequestPayload())
						.build()
		);
	}

	@When("a {string} request with the below payload and headers from context is sent to the metasfresh REST-API {string} and fulfills with {string} status code")
	public void metasfresh_rest_api_endpoint_api_external_ref_receives_request_with_additional_headers_and_below_payload(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String statusCode,
			@NonNull final String payload) throws IOException
	{
		final String payloadResolved = resolveContextVariables(payload);
		testContext.setRequestPayload(payloadResolved);

		performHTTPRequest(
				newAPIRequest()
						.endpointPath(endpointPath)
						.method(verb)
						.expectedStatusCode(Integer.parseInt(statusCode))
						.additionalHeaders(testContext.getHttpHeaders())
						.payload(payloadResolved)
						.build()
		);
	}

	@Then("the metasfresh REST-API responds with")
	public void the_metasfresh_REST_API_responds_with(@NonNull final String expectedResponse) throws JSONException
	{
		final String expectedResponseResolved = resolveContextVariables(expectedResponse);
		try
		{
			JSONAssert.assertEquals(expectedResponseResolved, testContext.getApiResponseBodyAsString(), JSONCompareMode.LENIENT);
		}
		catch (final AssertionError e)
		{ // JSONAssert doesn't give us the actual response
			throw new AssertionError(
					"Actual response:\n" + testContext.getApiResponseBodyAsString()
							+ "\n=================="
							+ "Expected response:\n" + expectedResponseResolved, /*we include*/e);
		}
	}

	/**
	 * Stores a REST endpoint path (context-variables resolved) into the test context, so a following
	 * "... with endpointPath from context ..." step can issue the request. Use for GET endpoints that take
	 * query parameters inline in the path.
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * When store REST endpointPath 'api/v2/currencyconversion/newestRates?fromCurrencyCode=EUR'
	 * }</pre>
	 */
	@When("store REST endpointPath {string}")
	public void store_rest_endpointPath(@NonNull final String endpointPath)
	{
		testContext.setEndpointPath(resolveContextVariables(endpointPath));
	}

	/**
	 * Asserts that the error message of the LAST response contains every value of the data table.
	 *
	 * <p>The counterpart for a {@code POST} of the error assertions that
	 * {@code a PUT request with below payload is sent to metasfresh REST-API … containing …} makes inline:
	 * it asserts nothing about the request, so it composes with any of the request steps above, and it
	 * needs no {@code AD_Message} error code — an exception that carries none (e.g. a missing-property or
	 * no-tax-found rejection) can still be pinned down by what its message says. Several rows are asserted
	 * against the same single {@code JsonErrorItem}, which is how a message naming more than one thing
	 * (a rate AND a category AND a scope) is checked. Values may use {@code @contextVariable@}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Value</b> — (required) substring the error message must contain<br>
	 * @cucumber.example
	 * <pre>
	 * Then the metasfresh REST-API error message contains:
	 *   | Value             |
	 *   | 19                |
	 *   | int-Transport     |
	 * </pre>
	 */
	@Then("the metasfresh REST-API error message contains:")
	public void the_metasfresh_REST_API_error_message_contains(@NonNull final DataTable dataTable) throws JsonProcessingException
	{
		final JsonError jsonError = testContext.getApiResponseBodyAs(JsonError.class);
		final JsonErrorItem errorItem = CollectionUtils.singleElement(jsonError.getErrors());
		final String actualMessage = errorItem.getMessage();

		DataTableRows.of(dataTable).forEach(row -> assertThat(actualMessage)
				.as(() -> "Error message of " + jsonError)
				.contains(resolveContextVariables(row.getAsString("Value"))));
	}

	/**
	 * Sends a request carrying NO authentication token to the given v2 endpoint and asserts the HTTP status code —
	 * used to prove an endpoint rejects unauthenticated callers ({@code 401}). An empty {@code Authorization} header
	 * is trimmed to absent by {@code UserAuthTokenFilter}, so the standard v2 auth rejects the request.
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * When a 'GET' request without authentication is sent to metasfresh REST-API 'api/v2/currencyconversion/currencies' expecting status '401'
	 * }</pre>
	 */
	@When("a {string} request without authentication is sent to metasfresh REST-API {string} expecting status {string}")
	public void unauthenticated_request(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String statusCode) throws IOException
	{
		performUnauthenticatedHTTPRequest(verb, endpointPath, Integer.parseInt(statusCode));
	}

	/**
	 * Sends a request without {@code Authorization} header and accepts any of the given status codes.
	 * <p>
	 * Use it for an endpoint whose status depends on the test environment, e.g. {@code health}, which answers
	 * 503 while a monitored backing service is not reachable.
	 * <pre>{@code
	 * When a 'GET' request without authentication is sent to metasfresh REST-API 'health' expecting one of the statuses '200,503'
	 * }</pre>
	 */
	@When("a {string} request without authentication is sent to metasfresh REST-API {string} expecting one of the statuses {string}")
	public void unauthenticated_request_expecting_one_of(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String statusCodes) throws IOException
	{
		final List<Integer> expectedStatusCodes = Arrays.stream(statusCodes.split(","))
				.map(String::trim)
				.map(Integer::parseInt)
				.collect(Collectors.toList());

		performUnauthenticatedHTTPRequest(verb, endpointPath, null); // the status is checked below against the list

		final APIResponse apiResponse = testContext.getApiResponse();
		assertThat(apiResponse.getStatusCode())
				.as("HTTP status of %s %s; response: %s", verb, endpointPath, apiResponse.getContent())
				.isIn(expectedStatusCodes);
	}

	/**
	 * Whether a request without token is rejected, and by what, depends on the endpoint: the {@code UserAuthTokenFilter} is only responsible for {@code /api},
	 * the management endpoints have a check of their own.
	 *
	 * @param expectedStatusCode {@code null} to skip the status check
	 */
	private void performUnauthenticatedHTTPRequest(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@Nullable final Integer expectedStatusCode) throws IOException
	{
		performHTTPRequest(
				APIRequest.builder()
						.authToken("") // no token -> UserAuthTokenFilter rejects with 401
						.endpointPath(resolveContextVariables(endpointPath))
						.method(verb)
						.payload(verb.equals("PUT") || verb.equals("POST") ? "{}" : null)
						.expectedStatusCode(expectedStatusCode)
						.build()
		);
	}

	@When("invoke {string} {string} with response code {string}")
	public void invoke_httpMethod_with_url(
			@NonNull final String verb,
			@NonNull final String endpointPath,
			@NonNull final String responseCode) throws IOException
	{
		performHTTPRequest(
				newAPIRequest()
						.endpointPath(resolveContextVariables(endpointPath))
						.method(verb)
						.expectedStatusCode(Integer.parseInt(responseCode))
						.build()
		);
	}

	@And("the returned request body of type {string} is:")
	public void validateWithCustomClass(@NonNull final String className, @NonNull final String expectedResponseBodyString) throws JsonProcessingException, ClassNotFoundException
	{
		final Class<?> expectedClass = Class.forName(className);

		final Object actualResponseBody = testContext.getApiResponseBodyAs(expectedClass);
		final Object expectedResponseBody = JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(resolveContextVariables(expectedResponseBodyString), expectedClass);

		assertThat(actualResponseBody).isEqualTo(expectedResponseBody);
	}

	@And("the actual response body is")
	public void validate_response_body(@NonNull final String expectedResponseBodyString) throws JsonProcessingException
	{
		final JsonTestResponse actualResponseBody = testContext.getApiResponseBodyAs(JsonTestResponse.class);
		final JsonTestResponse expectedResponseBody = JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(resolveContextVariables(expectedResponseBodyString), JsonTestResponse.class);

		assertThat(actualResponseBody.getMessageBody()).isEqualTo(expectedResponseBody.getMessageBody());
	}

	@And("the actual response body is empty")
	public void validate_empty_response_body()
	{
		final String responseJson = testContext.getApiResponse().getContent();

		assertThat(responseJson).isBlank();
	}

	@And("the actual non JSON response body is")
	public void validate_non_JSON_response_body(@NonNull final String responseBody)
	{
		final String content = testContext.getApiResponse().getContent();

		assertThat(content).isEqualTo(responseBody);
	}

	@When("add HTTP headers")
	public void add_http_header(@NonNull final DataTable dataTable)
	{
		final DataTableRows dataTableRows = DataTableRows.of(dataTable);

		final Map<String, String> additionalHeaders = new HashMap<>();

		for (final DataTableRow dataTableRow : dataTableRows.toList())
		{
			additionalHeaders.put(dataTableRow.getAsString("Key"), dataTableRow.getAsString("Value"));
		}

		testContext.setHttpHeaders(additionalHeaders);
	}

	@And("put REST context variables")
	public void putContextVariables(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::putContextVariable);
	}

	public void putContextVariable(@NonNull final DataTableRow row)
	{
		@NonNull final String variableName = row.getAsString("Name");
		String value = row.getAsOptionalString("Value").orElse("");

		final boolean isResolveVars = row.getAsOptionalBoolean("Resolve").orElse(true);
		if (isResolveVars)
		{
			value = resolveContextVariables(value);
		}

		testContext.setVariable(variableName, value);
	}

	/**
	 * Sends a PUT request to the given endpoint with the payload from the doc-string, asserts the HTTP status code,
	 * and validates the {@code JsonErrorItem} returned in the response body using a machine-readable error code.
	 *
	 * <p>All assertions are passed as inline Gherkin parameters so this step takes a single doc-string argument
	 * (the JSON payload) — Gherkin grammar forbids a step from taking both a DataTable and a DocString.
	 *
	 * <p>Parameters (all inline Gherkin expressions):
	 * <ul>
	 *   <li>{@code endpointPath} – REST endpoint path, e.g. {@code api/v2/bpartner/002}</li>
	 *   <li>{@code expectedStatusCode} – HTTP status code the server must return, e.g. {@code 422}</li>
	 *   <li>{@code expectErrorUserFriendly} – {@code true} or {@code false}; expected value of
	 *       {@code JsonErrorItem.isUserFriendlyError}</li>
	 *   <li>{@code expectErrorCode} – exact AD_Message key that must appear in {@code JsonErrorItem.errorCode},
	 *       e.g. {@code BPartnerCompositeOrgMismatch}</li>
	 *   <li>{@code expectErrorContaining} – substring that must appear in {@code JsonErrorItem.message}
	 *       (blank = not asserted). Use it to prove a parameterized AD_Message actually interpolated its
	 *       arguments, e.g. the path org code {@code 002} in the rendered message.</li>
	 * </ul>
	 *
	 * <p>The doc-string (the step's single argument) is the JSON request body.
	 *
	 * <p>Example:
	 * <pre>
	 * When a PUT request with below payload is sent to metasfresh REST-API 'api/v2/bpartner/002' expecting status '422' user-friendly 'true' error code 'BPartnerCompositeOrgMismatch' containing '002':
	 *   """
	 *   { "requestItems": [ { "bpartnerComposite": { "orgCode": "001" } } ] }
	 *   """
	 * </pre>
	 */
	@When("a PUT request with below payload is sent to metasfresh REST-API {string} expecting status {string} user-friendly {string} error code {string} containing {string}:")
	public void put_request_with_payload_and_error_assertions(
			@NonNull final String endpointPath,
			@NonNull final String expectedStatusCode,
			@NonNull final String expectErrorUserFriendly,
			@NonNull final String expectErrorCode,
			@NonNull final String expectErrorContaining,
			@NonNull final String payload) throws IOException
	{
		final String payloadResolved = resolveContextVariables(payload);
		testContext.setRequestPayload(payloadResolved);

		performHTTPRequest(
				newAPIRequest()
						.endpointPath(resolveContextVariables(endpointPath))
						.method("PUT")
						.payload(payloadResolved)
						.expectedStatusCode(Integer.parseInt(expectedStatusCode))
						.expectedErrorCode(expectErrorCode)
						.expectedErrorMessageContaining(StringUtils.trimBlankToNull(expectErrorContaining))
						.expectErrorUserFriendly(Boolean.parseBoolean(expectErrorUserFriendly))
						.build()
		);
	}

}
