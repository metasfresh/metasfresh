# Connect-Transport spec 1.9 feedback fixtures (neutral)

Test files in the layout the carrier writes to the feedback folder: `CSV/`, `PDF/`, `JPG/`.
They are built from the spec 1.9 examples with every personal value replaced by an invented one
(names, e-mail addresses incl. the ones in file names, addresses, customer numbers, coordinates,
free texts, tour and driver names, company names). Structure, column order, event types, result codes
and timestamp shapes are unchanged. Byte format as written by the carrier: ISO-8859-1, `;` separator,
every field in `"`, CRLF between rows, no trailing newline, `%NEWLINE%` for line breaks, `%uXXXX` for
characters outside ISO-8859-1. Do not re-save these files with an editor.

Own keys have the form `<A_|Z_><yyyyMMdd>-<N|T>-<C_BPartner_Location_ID>-<D|P>-<placeId>`; `A_` = pickup stop,
`Z_` = delivery stop of the same order. `D` = delivery of an order, `P` = return pickup (A = the customer, Z = the depot). Depot stops have a key without prefix.

| File | Case |
|---|---|
| `CSV/1796136351971_tour_assigned_dispatch_example.com.csv` | `tour_assigned`: depot start, pickup and delivery stops of two orders, depot end. Own keys; `ORDER_RESULT_CODE` 3050 (spec: Tour, planned). |
| `CSV/1796153130889_tour_finished_driver.one_example.com.csv` | `tour_finished`: same tour after completion; actual times, `ORDER_RESULT_CODE` 3099 (spec: Tour, finished OK); `ITEM_RC` 300 / 400. Own keys, depot rows. |
| `CSV/1796143453134_tour_cancelled_driver.two_example.com.csv` | `tour_cancelled`: tour code 1098; three orders (one, two packages, one with a text `Zustellung entfallen`); several rows per stop. Own keys. `ORDER_RESULT_CODE` of every row is the tour code 1098 (spec: Tour, abort: report a problem). `ITEM_RC` (result of the package): 300 = pickup package OK on the `A_` rows; 405 = delivery package missing on `Z_20261201-T-1000107-…` (spec: for deliveries after the scan 400 = OK, 405 = missing). 405 is not a stop result code. |
| `CSV/1796152215069_order_finished_driver.one_example.com_Z_20261201-N-1000101-D-0-12345.csv` | `order_finished`, one package, green code 29999 (drop-off permit), `ORDER_RESULT_TEXT` with `%NEWLINE%` and `%u20AC`. Own key, PDF name set but no PDF file (result without proof of delivery). |
| `CSV/1797537818022_order_finished_driver.one_example.com_Z_20261217-N-1000104-D-0-12345.csv` | `order_finished`, two packages (two rows, same stop), code 202 with signee, text with umlauts (ISO-8859-1 bytes). Own key. |
| `PDF/Z_20261217-N-1000104-D-0-12345.pdf` | One-page dummy proof of delivery of the two-package stop. |
| `CSV/1796160947958_order_cancelled_driver.three_example.com_Z_20261201-T-1000103-D-0-12345.csv` | `order_cancelled`, red code 1210, neutral `ORDER_RESULT_TEXT`. Own key. |
| `CSV/pickup_order_finished_A_Z.csv` | Return pickup (`-P-` key) finished: `A_` row = picked up at the customer (pickup code 100, signee, PDF name `A_…`, `ITEM_RC` 300), `Z_` row = handed in at the depot (delivery code 202, `ITEM_RC` 400). **Built from the spec 1.9 text; no real pickup sample yet.** |
| `CSV/pickup_order_cancelled_A_Z.csv` | Return pickup (`-P-` key) cancelled on both rows: pickup code 1110 on the `A_` row, delivery code 1210 on the `Z_` row. **Built from the spec 1.9 text; no real pickup sample yet.** |
| `PDF/A_20261201-N-1000108-P-0-12345.pdf` | One-page dummy confirmation of that pickup (customer side). **No real pickup sample yet.** |
| `CSV/1793912631307_lastmileinfo_driver.four_example.com.csv` | `lastmileinfo` (never processed, stays in the folder, FOREIGN case): only the Last Mile Info columns filled, photo id set. |
| `JPG/00000000-0000-4000-8000-0000000000b1.jpg` | 1x1 photo of that Last Mile Info; `JPG/` is never listed. |
| `CSV/1796200000000_order_finished_driver.one_example.com_Z_351-70001-7700001.csv` | `order_finished` with a key of the old ERP (`Z_<n>-<customerNo>-<orderNo>`, not our format): FOREIGN case, must be left untouched. |

Not represented: the multi-order stop variant of the carrier (a `/` in the ORDER_KEY, `_` in the PDF name); own-format keys never contain `/`.
