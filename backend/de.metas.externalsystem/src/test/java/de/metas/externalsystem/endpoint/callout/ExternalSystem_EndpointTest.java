/*
 * #%L
 * de.metas.externalsystem
 * %%
 * Copyright (C) 2026 metas GmbH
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


package de.metas.externalsystem.endpoint.callout;

import de.metas.externalsystem.endpoint.ExternalSystemEndpointRepository;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointService;
import de.metas.externalsystem.endpoint.TransportType;
import de.metas.externalsystem.model.I_ExternalSystem_Endpoint;
import org.adempiere.ad.callout.annotations.CalloutMethod;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The window's content type follows the transport and authentication type as soon as one of them is chosen: a {@code FormToken} endpoint
 * never shows the request-body default {@code application/json}, and any other HTTP endpoint is never left without the content type it
 * requires.
 */
public class ExternalSystem_EndpointTest
{
	private ExternalSystem_Endpoint callout;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		callout = new ExternalSystem_Endpoint(new ExternalSystemEndpointService(new ExternalSystemEndpointRepository()));
	}

	/** A record the window has just created: the column defaults are filled in, nothing is saved yet. */
	private static I_ExternalSystem_Endpoint newRecordInTheWindow()
	{
		final I_ExternalSystem_Endpoint endpoint = InterfaceWrapperHelper.newInstance(I_ExternalSystem_Endpoint.class);
		endpoint.setTransportType(TransportType.HTTP.getCode());
		endpoint.setContentType("application/json");
		return endpoint;
	}

	private static I_ExternalSystem_Endpoint savedHttpEndpoint(final String authType, final String contentType)
	{
		final I_ExternalSystem_Endpoint endpoint = newRecordInTheWindow();
		endpoint.setAuthType(authType);
		endpoint.setContentType(contentType);
		InterfaceWrapperHelper.saveRecord(endpoint);
		return endpoint;
	}

	@Test
	void newRecord_choosingFormToken_emptiesTheContentTypeDefault()
	{
		final I_ExternalSystem_Endpoint endpoint = newRecordInTheWindow();

		endpoint.setAuthType("FormToken");
		callout.updateContentTypeOfTheChosenConfiguration(endpoint);

		assertThat(endpoint.getContentType()).isNull();
	}

	/** The content type of a request body is no content type of the uploaded file, as on save. */
	@Test
	void savedTokenEndpoint_choosingFormToken_emptiesItsContentType()
	{
		final I_ExternalSystem_Endpoint endpoint = savedHttpEndpoint("Token", "application/xml");

		endpoint.setAuthType("FormToken");
		callout.updateContentTypeOfTheChosenConfiguration(endpoint);

		assertThat(endpoint.getContentType()).isNull();
	}

	/** The authentication type stays while another transport hides it: choosing HTTP again makes the endpoint FormToken again. */
	@Test
	void formTokenEndpoint_choosingHttpAgain_emptiesTheContentType()
	{
		final I_ExternalSystem_Endpoint endpoint = newRecordInTheWindow();
		endpoint.setAuthType("FormToken");
		endpoint.setTransportType(TransportType.SFTP.getCode());

		endpoint.setTransportType(TransportType.HTTP.getCode());
		endpoint.setContentType("application/json");
		callout.updateContentTypeOfTheChosenConfiguration(endpoint);

		assertThat(endpoint.getContentType()).isNull();
	}

	/** Every HTTP authentication type but FormToken requires a content type: leaving FormToken puts the column default back. */
	@Test
	void formTokenEndpointWithoutContentType_choosingToken_getsTheContentTypeDefault()
	{
		final I_ExternalSystem_Endpoint endpoint = savedHttpEndpoint("FormToken", null);

		endpoint.setAuthType("Token");
		callout.updateContentTypeOfTheChosenConfiguration(endpoint);

		assertThat(endpoint.getContentType()).isEqualTo("application/json");
	}

	@Test
	void formTokenEndpoint_choosingToken_keepsAChosenContentType()
	{
		final I_ExternalSystem_Endpoint endpoint = savedHttpEndpoint("FormToken", "text/plain");

		endpoint.setAuthType("Token");
		callout.updateContentTypeOfTheChosenConfiguration(endpoint);

		assertThat(endpoint.getContentType()).isEqualTo("text/plain");
	}

	/** Another transport hides the content type; the save puts it back to its column default. */
	@Test
	void choosingSftp_leavesTheContentTypeAlone()
	{
		final I_ExternalSystem_Endpoint endpoint = savedHttpEndpoint("Token", "application/xml");

		endpoint.setTransportType(TransportType.SFTP.getCode());
		callout.updateContentTypeOfTheChosenConfiguration(endpoint);

		assertThat(endpoint.getContentType()).isEqualTo("application/xml");
	}

	@Test
	void theCalloutFiresOnTheTransportAndTheAuthenticationType() throws NoSuchMethodException
	{
		final CalloutMethod calloutMethod = ExternalSystem_Endpoint.class
				.getMethod("updateContentTypeOfTheChosenConfiguration", I_ExternalSystem_Endpoint.class)
				.getAnnotation(CalloutMethod.class);

		assertThat(calloutMethod.columnNames()).containsExactlyInAnyOrder(
				I_ExternalSystem_Endpoint.COLUMNNAME_TransportType,
				I_ExternalSystem_Endpoint.COLUMNNAME_AuthType);
	}
}
