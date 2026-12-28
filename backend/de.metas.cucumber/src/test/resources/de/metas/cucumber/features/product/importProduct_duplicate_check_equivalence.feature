@from:cucumber
@ghActions:run_on_executor5
Feature: Product import - the duplicate checks flag the rows that the correlated checks flag
  The "not unique" checks (search key, UPC, vendor product number) compare the not yet imported staging rows of one client per organization.
  The staging rows of this feature are inserted directly, so that every column that takes part in a check can be set.
  The organizations are new in each run, so no other staging row can be a duplicate of a row of this feature.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2022-05-17T13:30:13+01:00[Europe/Berlin]
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Name        |
      | org_1                | ImportOrg 1 |
      | org_2                | ImportOrg 2 |
    And metasfresh contains C_BPartners:
      | Identifier | Value         |
      | bp_dc      | IMP_DC_Vendor |

  Scenario: T12 equivalence
    Given metasfresh contains I_Product duplicate check rows:
      | Identifier | AD_Org_ID.Identifier | AD_Client_ID | Value          | UPC           | C_BPartner_ID.Identifier | VendorProductNo | M_PriceList_Version_Name | M_HU_PI_Value | QtyCU | I_IsImported |
      # duplicates within one org: search key only, search key + UPC, search key + business partner + vendor product number
      | val_1      | org_1                |              | IMP_DC_VAL     |               |                          |                 |                          |               |       | N            |
      | val_2      | org_1                |              | IMP_DC_VAL     |               |                          |                 |                          |               |       | N            |
      | upc_1      | org_1                |              | IMP_DC_UPC     | 4012345734801 |                          |                 |                          |               |       | N            |
      | upc_2      | org_1                |              | IMP_DC_UPC     | 4012345734801 |                          |                 |                          |               |       | N            |
      | ven_1      | org_1                |              | IMP_DC_VEN     |               | bp_dc                    | IMP_DC_VPN_1    |                          |               |       | N            |
      | ven_2      | org_1                |              | IMP_DC_VEN     |               | bp_dc                    | IMP_DC_VPN_1    |                          |               |       | N            |
      # the same keys in two orgs: not flagged
      | x_org1     | org_1                |              | IMP_DC_ORG     | 4012345734802 | bp_dc                    | IMP_DC_VPN_2    |                          |               |       | N            |
      | x_org2     | org_2                |              | IMP_DC_ORG     | 4012345734802 | bp_dc                    | IMP_DC_VPN_2    |                          |               |       | N            |
      # NULL price list version name, packing and quantity inside a duplicate group: GROUP BY treats the NULLs as equal
      | nul_1      | org_1                |              | IMP_DC_NUL     | 4012345734803 | bp_dc                    | IMP_DC_VPN_3    |                          |               |       | N            |
      | nul_2      | org_1                |              | IMP_DC_NUL     | 4012345734803 | bp_dc                    | IMP_DC_VPN_3    |                          |               |       | N            |
      # the same, with price list version name, packing and quantity set
      | set_1      | org_1                |              | IMP_DC_SET     | 4012345734804 | bp_dc                    | IMP_DC_VPN_4    | IMP_DC_PLV               | IMP_DC_HU     | 10    | N            |
      | set_2      | org_1                |              | IMP_DC_SET     | 4012345734804 | bp_dc                    | IMP_DC_VPN_4    | IMP_DC_PLV               | IMP_DC_HU     | 10    | N            |
      # the same search key and UPC, but another quantity: another group
      | qty_1      | org_1                |              | IMP_DC_QTY     | 4012345734805 |                          |                 |                          |               | 1     | N            |
      | qty_2      | org_1                |              | IMP_DC_QTY     | 4012345734805 |                          |                 |                          |               | 2     | N            |
      # NULL search key and NULL UPC: never flagged
      | nokey_1    | org_1                |              |                |               |                          |                 |                          |               |       | N            |
      | nokey_2    | org_1                |              |                |               |                          |                 |                          |               |       | N            |
      # one row of the pair is imported already: it counts for the UPC and the vendor check, not for the search key check
      | imp_1      | org_1                |              | IMP_DC_IMP     | 4012345734806 | bp_dc                    | IMP_DC_VPN_5    |                          |               |       | Y            |
      | imp_2      | org_1                |              | IMP_DC_IMP     | 4012345734806 | bp_dc                    | IMP_DC_VPN_5    |                          |               |       | N            |
      # the same keys in two clients: not flagged; a pair inside the second client is
      | cl_1       | org_1                |              | IMP_DC_CLI     | 4012345734807 | bp_dc                    | IMP_DC_VPN_6    |                          |               |       | N            |
      | cl_0       | org_1                | 0            | IMP_DC_CLI     | 4012345734807 | bp_dc                    | IMP_DC_VPN_6    |                          |               |       | N            |
      | cl0_a      | org_1                | 0            | IMP_DC_CL0     | 4012345734808 | bp_dc                    | IMP_DC_VPN_7    |                          |               |       | N            |
      | cl0_b      | org_1                | 0            | IMP_DC_CL0     | 4012345734808 | bp_dc                    | IMP_DC_VPN_7    |                          |               |       | N            |
      # NULL vendor product number with a business partner: never flagged by the vendor check, the search key pair still is
      | vn_1       | org_1                |              | IMP_DC_VNN     |               | bp_dc                    |                 |                          |               |       | N            |
      | vn_2       | org_1                |              | IMP_DC_VNN     |               | bp_dc                    |                 |                          |               |       | N            |
      # the same search key, UPC and vendor product number, but NULL vs a value in the price list version name: another group
      | pn_1       | org_1                |              | IMP_DC_PLN     | 4012345734809 | bp_dc                    | IMP_DC_VPN_9    |                          |               |       | N            |
      | pn_2       | org_1                |              | IMP_DC_PLN     | 4012345734809 | bp_dc                    | IMP_DC_VPN_9    | IMP_DC_PLV               |               |       | N            |
    Then the old and new duplicate checks flag the same I_Product rows
    And for the Value check the old SQL flags "val_1,val_2,upc_1,upc_2,ven_1,ven_2,nul_1,nul_2,set_1,set_2,vn_1,vn_2,cl0_a,cl0_b" and the new SQL flags "val_1,val_2,upc_1,upc_2,ven_1,ven_2,nul_1,nul_2,set_1,set_2,vn_1,vn_2,cl0_a,cl0_b"
    And for the UPC check the old SQL flags "upc_1,upc_2,nul_1,nul_2,set_1,set_2,imp_2,cl0_a,cl0_b" and the new SQL flags "upc_1,upc_2,nul_1,nul_2,set_1,set_2,imp_2,cl0_a,cl0_b"
    And for the vendor check the old SQL flags "ven_1,ven_2,nul_1,nul_2,set_1,set_2,imp_2,cl0_a,cl0_b" and the new SQL flags "ven_1,ven_2,nul_1,nul_2,set_1,set_2,imp_2,cl0_a,cl0_b"

  Scenario: T12 inactive duplicate
    An inactive staging row is not validated, so it must not make an active row of the same organization a duplicate of the search key.
    Given metasfresh contains I_Product duplicate check rows:
      | Identifier | AD_Org_ID.Identifier | Value         | UPC           | C_BPartner_ID.Identifier | VendorProductNo | IsActive |
      | A_V        | org_1                | IMP_DC_INA_V  |               |                          |                 | Y        |
      | B_V        | org_1                | IMP_DC_INA_V  |               |                          |                 | N        |
      | A_U        | org_1                | IMP_DC_INA_U  | 4012345734811 |                          |                 | Y        |
      | B_U        | org_1                | IMP_DC_INA_U  | 4012345734811 |                          |                 | N        |
      | A_P        | org_1                | IMP_DC_INA_P  |               | bp_dc                    | IMP_DC_VPN_8    | Y        |
      | B_P        | org_1                | IMP_DC_INA_P  |               | bp_dc                    | IMP_DC_VPN_8    | N        |
    Then for the UPC check the old SQL flags "A_U,B_U" and the new SQL flags "A_U"
    And for the vendor check the old SQL flags "A_P,B_P" and the new SQL flags "A_P"
    And for the Value check the old SQL flags "A_V,B_V,A_U,B_U,A_P,B_P" and the new SQL flags "-"
