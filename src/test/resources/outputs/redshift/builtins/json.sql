--#[json-00]
SELECT JSON_PARSE("t"."col_string") AS "j" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-01]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN NULL ELSE JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-02]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', '0', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', '0', true)) THEN NULL ELSE COALESCE(TRY_CAST(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', '0', true) AS INT), TRY_CAST(TRY_CAST(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', 'b', '0', true) AS DOUBLE PRECISION) AS INT)) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-03]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a b', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a b', true)) THEN NULL ELSE CASE WHEN LOWER(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a b', true)) = 'true' THEN true WHEN LOWER(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a b', true)) = 'false' THEN false ELSE TRY_CAST(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a b', true) AS DOUBLE PRECISION) <> 0 END END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-04]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true)) THEN NULL ELSE TRY_CAST(TRY_CAST(JSON_EXTRACT_PATH_TEXT(JSON_EXTRACT_ARRAY_ELEMENT_TEXT("t"."col_string", 1, true), 'a', true) AS DOUBLE PRECISION) AS DECIMAL(10,2)) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-05]
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true)) THEN NULL ELSE TRY_CAST(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true) AS DOUBLE PRECISION) END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-06]
SELECT CASE WHEN CAN_JSON_PARSE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) ELSE ('"' || REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true), '\\', '\\\\'), '"', '\\"')) || '"' END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-07]
SELECT JSON_PARSE(CASE WHEN JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true) IS NULL THEN NULL ELSE ('[' || CASE WHEN CAN_JSON_PARSE(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true)) THEN JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true) ELSE ('"' || REPLACE(REPLACE(JSON_EXTRACT_PATH_TEXT(JSON_SERIALIZE(JSON_PARSE("t"."col_string")), 'a', true), '\\', '\\\\'), '"', '\\"')) || '"' END) || ']' END) AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-08]
SELECT CASE WHEN "t"."col_string" IS NULL THEN NULL ELSE JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', '1', true) IS NOT NULL END AS "v" FROM "default"."T_ALL_TYPES" AS "t";

--#[json-09]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="FROM over a JSON value is not supported for Redshift yet"}];

--#[json-10]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="FROM over a JSON value is not supported for Redshift yet"}];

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
SELECT CASE WHEN IS_VALID_JSON(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) OR IS_VALID_JSON_ARRAY(JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true)) THEN NULL ELSE JSON_EXTRACT_PATH_TEXT("t"."col_string", 'a', true) END AS "v" FROM "default"."T_ALL_TYPES" AS "t" WHERE CASE WHEN "t"."col_string" IS NULL THEN NULL ELSE JSON_EXTRACT_PATH_TEXT("t"."col_string", 'b', true) IS NOT NULL END;
