--#[json-00]
SELECT "json"("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-01]
SELECT CASE WHEN json_valid("t"."col_string") THEN CASE WHEN json_type("t"."col_string", '$.a') = 'OBJECT' OR json_type("t"."col_string", '$.a') = 'ARRAY' THEN NULL ELSE json_extract_string("t"."col_string", '$.a') END END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-02]
SELECT CASE WHEN json_valid("t"."col_string") THEN CASE WHEN json_type("t"."col_string", '$.a.b[0]') = 'OBJECT' OR json_type("t"."col_string", '$.a.b[0]') = 'ARRAY' THEN NULL ELSE CASE WHEN json_type("t"."col_string", '$.a.b[0]') = 'BOOLEAN' THEN TRY_CAST(TRY_CAST(json_extract_string("t"."col_string", '$.a.b[0]') AS BOOLEAN) AS INT) ELSE TRY_CAST(round_even(TRY_CAST(json_extract_string("t"."col_string", '$.a.b[0]') AS DECIMAL(38,9)), 0) AS INT) END END END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-03]
SELECT CASE WHEN json_valid("t"."col_string") THEN CASE WHEN json_type("t"."col_string", '$."a b"') = 'OBJECT' OR json_type("t"."col_string", '$."a b"') = 'ARRAY' THEN NULL ELSE CASE WHEN json_type("t"."col_string", '$."a b"') = 'BIGINT' OR json_type("t"."col_string", '$."a b"') = 'UBIGINT' OR json_type("t"."col_string", '$."a b"') = 'DOUBLE' THEN TRY_CAST(TRY_CAST(json_extract_string("t"."col_string", '$."a b"') AS DOUBLE) AS BOOLEAN) ELSE TRY_CAST(json_extract_string("t"."col_string", '$."a b"') AS BOOLEAN) END END END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-04]
SELECT CASE WHEN json_valid("t"."col_string") THEN CASE WHEN json_type("t"."col_string", '$[1].a') = 'OBJECT' OR json_type("t"."col_string", '$[1].a') = 'ARRAY' THEN NULL ELSE TRY_CAST(json_extract_string("t"."col_string", '$[1].a') AS DECIMAL(10,2)) END END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-05]
SELECT CASE WHEN json_type("json"("t"."col_string"), '$.a') = 'OBJECT' OR json_type("json"("t"."col_string"), '$.a') = 'ARRAY' THEN NULL ELSE TRY_CAST(json_extract_string("json"("t"."col_string"), '$.a') AS DOUBLE) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-06]
SELECT CASE WHEN json_valid("t"."col_string") THEN CAST(json_extract("t"."col_string", '$.a') AS VARCHAR) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-07]
SELECT CASE WHEN json_extract("json"("t"."col_string"), '$.a') IS NULL THEN NULL ELSE json_array(json_extract("json"("t"."col_string"), '$.a')) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-08]
SELECT CASE WHEN "t"."col_string" IS NULL THEN NULL WHEN json_valid("t"."col_string") THEN json_exists("t"."col_string", '$.a[1]') ELSE false END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-09]
SELECT CASE WHEN json_type("i", '$.sku') = 'OBJECT' OR json_type("i", '$.sku') = 'ARRAY' THEN NULL ELSE json_extract_string("i", '$.sku') END AS "sku" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST(json_extract("json"("o"."col_string"), '$.items') AS JSON[])) AS "_i"("i");

--#[json-10]
SELECT "i" AS "v" FROM "default"."T_ALL_TYPES" AS "o" CROSS JOIN UNNEST(CAST("json"("o"."col_string") AS JSON[])) AS "_i"("i");

--#[json-11]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with the path 'strict $.a' is not supported yet: only lax mode with .member and [n] steps is"}];

--#[json-12]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with the path 'lax $.a[*]' is not supported yet: only lax mode with .member and [n] steps is"}];

--#[json-13]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with PASSING is not supported yet"}];

--#[json-14]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with DEFAULT ON EMPTY is not supported yet"}];

--#[json-15]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY ... WITH CONDITIONAL ARRAY WRAPPER is not supported yet"}];

--#[json-16]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY with OMIT QUOTES is not supported yet"}];

--#[json-17]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON(... WITH UNIQUE KEYS) is not supported yet"}];

--#[json-18]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE RETURNING DATE is not supported yet"}];

--#[json-19]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY with RETURNING is not supported yet"}];

--#[json-20]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_EXISTS with TRUE ON ERROR is not supported yet"}];

--#[json-21]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with an input of type DYNAMIC is not supported yet"}];

--#[json-22]
SELECT CASE WHEN json_valid("t"."col_string") THEN CASE WHEN json_type("t"."col_string", '$.a') = 'OBJECT' OR json_type("t"."col_string", '$.a') = 'ARRAY' THEN NULL ELSE json_extract_string("t"."col_string", '$.a') END END AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE CASE WHEN "t"."col_string" IS NULL THEN NULL WHEN json_valid("t"."col_string") THEN json_exists("t"."col_string", '$.b') ELSE false END;
