@from:cucumber
@ghActions:run_on_executor5
Feature: I_BPartner import matches existing locations by ExternalId and C_Location address fields
  The import pre-step resolves I_BPartner.C_BPartner_Location_ID for rows of an existing partner:
  - first by the row's C_BPartner_Location_ExternalId
  - then by the C_Location address fields (Address1, Address2, City, Postal, Postal_Add, region, country)
  The location ExternalId identifies the location: a location with another ExternalId is never matched on the address fields,
  even when its C_Location has the same address fields.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2022-05-17T13:30:13+01:00[Europe/Berlin]
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsCustomer |
      | customer   | Y          |


# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
  @from:cucumber
  Scenario: a ship-to row with the main location's address fields but another ExternalId is not matched to the main location
    Given metasfresh contains C_BPartner_Locations:
      | Identifier   | C_BPartner_ID | ExternalId | C_Country_ID | Address1           | Address2 | City | Postal | Postal_Add | C_Region_ID         |
      | mainLocation | customer      | MAIN       | DE           | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen |
    And metasfresh contains I_BPartner:
      | Identifier | C_BPartner_ID | IsCustomer | C_BPartner_Location_ExternalId | Address1           | Address2 | City | Postal | Postal_Add | RegionName          | CountryCode |
      | shipToRow  | customer      | Y          | SHIPTO                         | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen | DE          |
    When the BPartnerImportProcess is invoked
    Then validate I_BPartner:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID |
      | shipToRow  | customer      | null                   |


# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
  @from:cucumber
  Scenario: a row whose ExternalId is the location's ExternalId padded with spaces is matched to that location, not to an older location without ExternalId with the same address fields
    Given metasfresh contains C_BPartner_Locations:
      | Identifier      | C_BPartner_ID | GLN           | ExternalId | C_Country_ID | Address1           | Address2 | City | Postal | Postal_Add | C_Region_ID         |
      | noExternalIdLoc | customer      | 4012345000016 |            | DE           | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen |
      | mainLocation    | customer      | 4012345000023 | MAIN       | DE           | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen |
    And metasfresh contains I_BPartner:
      | Identifier | C_BPartner_ID | IsCustomer | C_BPartner_Location_ExternalId | Address1           | Address2 | City | Postal | Postal_Add | RegionName          | CountryCode |
      | paddedRow  | customer      | Y          | MAIN                           | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen | DE          |
    And the C_BPartner_Location_ExternalId of I_BPartner "paddedRow" is padded with spaces
    When the BPartnerImportProcess is invoked
    Then validate I_BPartner:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID |
      | paddedRow  | customer      | mainLocation           |


# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
  @from:cucumber
  Scenario: two locations without ExternalId with the same address fields: a row without ExternalId is matched to the older one
    Given metasfresh contains C_BPartner_Locations:
      | Identifier       | C_BPartner_ID | GLN           | C_Country_ID | Address1           | Address2 | City | Postal | Postal_Add | C_Region_ID         | IsBillToDefault | IsShipToDefault |
      | billToLocation   | customer      | 4012345000016 | DE           | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen | Y               | N               |
      | deliveryLocation | customer      | 4012345000023 | DE           | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen | N               | Y               |
    And metasfresh contains I_BPartner:
      | Identifier | C_BPartner_ID | IsCustomer | Address1           | Address2 | City | Postal | Postal_Add | RegionName          | CountryCode |
      | addressRow | customer      | Y          | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen | DE          |
    When the BPartnerImportProcess is invoked
    Then validate I_BPartner:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID |
      | addressRow | customer      | billToLocation         |


# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
# ###############################################################################################################################################
  @from:cucumber
  Scenario: a row without ExternalId is matched on the address fields to a location that has an ExternalId
    Given metasfresh contains C_BPartner_Locations:
      | Identifier   | C_BPartner_ID | ExternalId | C_Country_ID | Address1           | Address2 | City | Postal | Postal_Add | C_Region_ID         |
      | mainLocation | customer      | MAIN       | DE           | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen |
    And metasfresh contains I_BPartner:
      | Identifier | C_BPartner_ID | IsCustomer | Address1           | Address2 | City | Postal | Postal_Add | RegionName          | CountryCode |
      | addressRow | customer      | Y          | Industriestraße 12 | Tor 2    | Köln | 50735  | 1001       | Nordrhein-Westfalen | DE          |
    When the BPartnerImportProcess is invoked
    Then validate I_BPartner:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID |
      | addressRow | customer      | mainLocation           |
