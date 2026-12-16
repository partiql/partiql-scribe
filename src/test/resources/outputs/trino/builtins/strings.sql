--#[trim-00]
SELECT TRIM(BOTH FROM "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[trim-01]
SELECT TRIM(BOTH FROM "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[trim-02]
SELECT TRIM(LEADING FROM "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[trim-03]
SELECT TRIM(TRAILING FROM "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[trim-04]
SELECT TRIM(BOTH 'xxx' FROM "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[trim-05]
SELECT TRIM(LEADING 'xxx' FROM "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[trim-06]
SELECT TRIM(TRAILING 'xxx' FROM "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[substring-00]
SELECT SUBSTRING("T"."c", 2) AS "_1" FROM "default"."T" AS "T";

--#[substring-01]
SELECT SUBSTRING("T"."c", 2, 3) AS "_1" FROM "default"."T" AS "T";

--#[substring-02]
SELECT SUBSTRING("T"."c", 2) AS "_1" FROM "default"."T" AS "T";

--#[substring-03]
SELECT SUBSTRING("T"."c", 2, 3) AS "_1" FROM "default"."T" AS "T";

--#[substring-10]
[ScribeException{code=UNSUPPORTED_OPERATION, message="Scribe rejects Trino substring with a literal start less than 1 because Trino accepts start values less than 1 with different semantics. Non-literal start/length expressions are passed through unchanged."}];

--#[substring-11]
[ScribeException{code=UNSUPPORTED_OPERATION, message="Scribe rejects Trino substring with a literal start less than 1 because Trino accepts start values less than 1 with different semantics. Non-literal start/length expressions are passed through unchanged."}];

--#[substring-12]
[ScribeException{code=UNSUPPORTED_OPERATION, message="Scribe rejects Trino substring with a literal start less than 1 because Trino accepts start values less than 1 with different semantics. Non-literal start/length expressions are passed through unchanged."}];

--#[substring-13]
[ScribeException{code=UNSUPPORTED_OPERATION, message="Scribe rejects Trino substring with a literal start less than 1 because Trino accepts start values less than 1 with different semantics. Non-literal start/length expressions are passed through unchanged."}];

--#[substring-14]
[ScribeException{code=UNSUPPORTED_OPERATION, message="Scribe rejects Trino substring with a literal start less than 1 because Trino accepts start values less than 1 with different semantics. Non-literal start/length expressions are passed through unchanged."}];

--#[position-00]
SELECT POSITION('a' IN "T"."c") AS "_1" FROM "default"."T" AS "T";

--#[char-length-00]
SELECT length("T"."c") AS "_1" FROM "default"."T" AS "T";

--#[char-length-01]
SELECT length("T"."d"."e") AS "_1" FROM "default"."T" AS "T";

--#[char-length-02]
SELECT length(element_at("T_ALL_TYPES"."col_list_string", 2)) AS "_1" FROM "default"."T_ALL_TYPES" AS "T_ALL_TYPES";

--#[replace-00]
SELECT REPLACE("T"."c", 'a', 'b') AS "_1" FROM "default"."T" AS "T";

--#[split-00]
SELECT SPLIT("T"."c", ',') AS "_1" FROM "default"."T" AS "T";

--#[split-01]
SELECT SPLIT("T"."c", '.') AS "_1" FROM "default"."T" AS "T";

--#[split-02]
SELECT SPLIT("T"."c", '|') AS "_1" FROM "default"."T" AS "T";

--#[split-03]
SELECT SPLIT("T"."c", '\') AS "_1" FROM "default"."T" AS "T";

--#[split-04]
SELECT SPLIT("T"."c", '::') AS "_1" FROM "default"."T" AS "T";

--#[split-05]
SELECT SPLIT("T"."c", "T"."z") AS "_1" FROM "default"."T" AS "T";

--#[split-06]
SELECT SPLIT("T"."c", '[a-z]+') AS "_1" FROM "default"."T" AS "T";

--#[split-07]
SELECT SPLIT("T"."z", "T"."c") AS "_1" FROM "default"."T" AS "T";

-- This will be runtime exception
--#[split-08]
SELECT SPLIT("T"."c", '') AS "_1" FROM "default"."T" AS "T";

--#[builtins-strings-lower-00]
SELECT "lower"("T"."c") AS "_1" FROM "default"."T" AS "T";

--#[builtins-strings-lower-01]
SELECT "lower"("T"."d"."e") AS "_1" FROM "default"."T" AS "T";

--#[builtins-strings-lower-02]
SELECT "lower"(element_at("T_ALL_TYPES"."col_list_string", 2)) AS "_1" FROM "default"."T_ALL_TYPES" AS "T_ALL_TYPES";

--#[builtins-strings-upper-00]
SELECT "upper"("T"."c") AS "_1" FROM "default"."T" AS "T";

--#[builtins-strings-upper-01]
SELECT "upper"("T"."d"."e") AS "_1" FROM "default"."T" AS "T";

--#[builtins-strings-upper-02]
SELECT "upper"(element_at("T_ALL_TYPES"."col_list_string", 2)) AS "_1" FROM "default"."T_ALL_TYPES" AS "T_ALL_TYPES";
