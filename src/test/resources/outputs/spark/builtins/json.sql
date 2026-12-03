--#[json-00]
SELECT `t`.`col_string` AS `j` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-01]
SELECT `get_json_object`(`t`.`col_string`, '$.a') AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-02]
SELECT TRY_CAST(`bround`(TRY_CAST(`get_json_object`(`t`.`col_string`, '$.a.b[0]') AS DECIMAL(38,9)), 0) AS INT) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-03]
SELECT CASE WHEN `lower`(`get_json_object`(`t`.`col_string`, '$.a b')) = 'true' THEN true WHEN `lower`(`get_json_object`(`t`.`col_string`, '$.a b')) = 'false' THEN false ELSE TRY_CAST(`get_json_object`(`t`.`col_string`, '$.a b') AS DOUBLE) <> 0 END AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-04]
SELECT TRY_CAST(`get_json_object`(`t`.`col_string`, '$[1].a') AS DECIMAL(10,2)) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-05]
SELECT TRY_CAST(`get_json_object`(`t`.`col_string`, '$.a') AS DOUBLE) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-06]
SELECT `get_json_object`(`t`.`col_string`, '$.a') AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-07]
SELECT CASE WHEN `get_json_object`(`t`.`col_string`, '$.a') IS NULL THEN NULL ELSE ('[' || `get_json_object`(`t`.`col_string`, '$.a')) || ']' END AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-08]
SELECT CASE WHEN `t`.`col_string` IS NULL THEN NULL ELSE `get_json_object`(`t`.`col_string`, '$.a[1]') IS NOT NULL END AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-09]
SELECT `get_json_object`(`i`, '$.sku') AS `sku` FROM `default`.`T_ALL_TYPES` AS `o` LATERAL VIEW `EXPLODE`(`from_json`(`get_json_object`(`o`.`col_string`, '$.items'), 'array<string>')) `_i` AS `i`;

--#[json-10]
SELECT `i` AS `v` FROM `default`.`T_ALL_TYPES` AS `o` LATERAL VIEW `EXPLODE`(`from_json`(`o`.`col_string`, 'array<string>')) `_i` AS `i`;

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
SELECT `get_json_object`(`t`.`col_string`, '$.a') AS `v` FROM `default`.`T_ALL_TYPES` AS `t` WHERE CASE WHEN `t`.`col_string` IS NULL THEN NULL ELSE `get_json_object`(`t`.`col_string`, '$.b') IS NOT NULL END;
