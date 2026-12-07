--#[json-00]
SELECT `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1) AS `j` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-01]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-02]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a.b[0]')), `j` -> TRY_CAST(`bround`(TRY_CAST(CASE `j` WHEN 'true' THEN '1' WHEN 'false' THEN '0' ELSE `get_json_object`(`j`, '$') END AS DECIMAL(38,19)), 0) AS INT)), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-03]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a b')), `j` -> CASE `lower`(`trim`(`get_json_object`(`j`, '$'))) WHEN 'true' THEN true WHEN 'false' THEN false ELSE TRY_CAST(`j` AS DOUBLE) <> 0 END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-04]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*][1].a')), `j` -> TRY_CAST(CASE `j` WHEN 'true' THEN '1' WHEN 'false' THEN '0' ELSE `get_json_object`(`j`, '$') END AS DECIMAL(10,2))), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-05]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1)) || ']', '$[*].a')), `j` -> TRY_CAST(CASE `j` WHEN 'true' THEN '1' WHEN 'false' THEN '0' ELSE `get_json_object`(`j`, '$') END AS DOUBLE)), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-06]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*]')), `j` -> CASE WHEN `array_contains`(`json_object_keys`(`j`), 'a') THEN COALESCE(`get_json_object`(('[' || `j`) || ']', '$[*].a'), 'null') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-07]
SELECT ('[' || `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1)) || ']', '$[*]')), `j` -> CASE WHEN `array_contains`(`json_object_keys`(`j`), 'a') THEN COALESCE(`get_json_object`(('[' || `j`) || ']', '$[*].a'), 'null') END), 1)) || ']' AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-08]
SELECT `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN CASE WHEN `j` IS NOT NULL THEN `get_json_object`(('[' || `j`) || ']', '$[*].a[1]') IS NOT NULL END ELSE CASE WHEN `j` IS NOT NULL THEN false END END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-09]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `i`) || ']', '$[*].sku')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `sku` FROM `default`.`T_ALL_TYPES` AS `o` LATERAL VIEW `EXPLODE`(`element_at`(`transform`(ARRAY(`element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`o`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1)) || ']', '$[*]')), `j` -> CASE WHEN `array_contains`(`json_object_keys`(`j`), 'items') THEN COALESCE(`get_json_object`(('[' || `j`) || ']', '$[*].items'), 'null') END), 1)), `j` -> CASE WHEN `json_array_length`(`j`) IS NOT NULL THEN `transform`(`from_json`(`j`, 'array<string>'), (`e`, `i`) -> `get_json_object`(('[' || `j`) || ']', `format_string`('$[*][%d]', `i`))) WHEN `j` IS NOT NULL THEN `raise_error`('FROM over a value of type JSON that is not an array') END), 1)) `_i` AS `i`;

--#[json-10]
SELECT `i` AS `v` FROM `default`.`T_ALL_TYPES` AS `o` LATERAL VIEW `EXPLODE`(`element_at`(`transform`(ARRAY(`element_at`(`transform`(ARRAY(`o`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1)), `j` -> CASE WHEN `json_array_length`(`j`) IS NOT NULL THEN `transform`(`from_json`(`j`, 'array<string>'), (`e`, `i`) -> `get_json_object`(('[' || `j`) || ']', `format_string`('$[*][%d]', `i`))) WHEN `j` IS NOT NULL THEN `raise_error`('FROM over a value of type JSON that is not an array') END), 1)) `_i` AS `i`;

--#[json-11]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'strict $.a' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-12]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'lax $.a[*]' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-13]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE PASSING is not supported yet"}];

--#[json-14]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE DEFAULT ON EMPTY is not supported yet"}];

--#[json-15]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY WITH CONDITIONAL ARRAY WRAPPER is not supported yet"}];

--#[json-16]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY OMIT QUOTES is not supported yet"}];

--#[json-17]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON(... WITH UNIQUE KEYS) is not supported yet"}];

--#[json-18]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE RETURNING DATE is not supported yet"}];

--#[json-19]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY RETURNING is not supported yet"}];

--#[json-20]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_EXISTS TRUE ON ERROR is not supported yet"}];

--#[json-21]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE with an input that isn't a string or a value of type JSON when the query is compiled is not supported yet"}];

--#[json-22]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t` WHERE `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN CASE WHEN `j` IS NOT NULL THEN COALESCE(`array_contains`(`json_object_keys`(`get_json_object`(('[' || `j`) || ']', '$[*]')), 'b'), false) END ELSE CASE WHEN `j` IS NOT NULL THEN false END END), 1);

--#[json-23]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(CAST(NULL AS VARCHAR(20))), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-24]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_char`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-25]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> TRY_CAST(`bround`(TRY_CAST(CASE `j` WHEN 'true' THEN '1' WHEN 'false' THEN '0' ELSE `get_json_object`(`j`, '$') END AS DECIMAL(38,19)), 0) AS SMALLINT)), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-26]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> TRY_CAST(`bround`(TRY_CAST(CASE `j` WHEN 'true' THEN '1' WHEN 'false' THEN '0' ELSE `get_json_object`(`j`, '$') END AS DECIMAL(38,19)), 0) AS TINYINT)), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-27]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> TRY_CAST(CASE `j` WHEN 'true' THEN '1' WHEN 'false' THEN '0' ELSE `get_json_object`(`j`, '$') END AS REAL)), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-28]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> `left`(CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END, 10)), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-29]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> `rpad`(CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END, 5, ' ')), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-30]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a[0][1].b')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-31]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*][0][1]')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-32]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a"b')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-33]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a.0')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-34]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a.b.c.d.e.f')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-35]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*]')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-36]
SELECT ('[' || `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*]')), `j` -> CASE WHEN `array_contains`(`json_object_keys`(`j`), 'a') THEN COALESCE(`get_json_object`(('[' || `j`) || ']', '$[*].a'), 'null') END), 1)) || ']' AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-37]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_QUERY EMPTY ARRAY ON EMPTY is not supported yet"}];

--#[json-38]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE DEFAULT ON ERROR is not supported yet"}];

--#[json-39]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_EXISTS UNKNOWN ON ERROR is not supported yet"}];

--#[json-40]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="ITERATE is not yet supported"}];

--#[json-41]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Comparing a value of type JSON is not supported"}];

--#[json-42]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Grouping by a value of type JSON is not supported"}];

--#[json-43]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Ordering by a value of type JSON is not supported"}];

--#[json-44]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="DISTINCT over a value of type JSON is not supported"}];

--#[json-45]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="UNION, INTERSECT or EXCEPT without ALL over a value of type JSON is not supported"}];

--#[json-46]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="More than 8 SQL/JSON operators nested in one another is not supported"}];

--#[json-47]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a\\b')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-48]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*][\u0027a.b\u0027]')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-49]
SELECT `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_struct_simple`.`level1_col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*].a')), `j` -> CASE WHEN `left`(`j`, 1) NOT IN ('{', '[', 'n') THEN `get_json_object`(`j`, '$') END), 1) AS `v` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-50]
SELECT ('[' || `element_at`(`transform`(ARRAY(`get_json_object`(('[' || `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` END), 1)) || ']', '$[*]')), `j` -> CASE WHEN `array_contains`(`json_object_keys`(`j`), 'a') THEN COALESCE(`get_json_object`(('[' || `j`) || ']', '$[*].a'), 'null') END), 1)) || ']' AS `v` FROM `default`.`T_ALL_TYPES` AS `t` WHERE `element_at`(`transform`(ARRAY(`element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1)), `j` -> CASE WHEN `j` IS NOT NULL THEN COALESCE(`array_contains`(`json_object_keys`(`get_json_object`(('[' || `j`) || ']', '$[*]')), 'b'), false) END), 1);

--#[json-51]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="JSON_VALUE path 'lax $[2147483648]' is not supported yet; use a lax path with only member and [n] steps"}];

--#[json-52]
(SELECT `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1) AS `j` FROM `default`.`T_ALL_TYPES` AS `t`) UNION ALL (SELECT `element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1) AS `j` FROM `default`.`T_ALL_TYPES` AS `t`);

--#[json-53]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MAX of a value of type JSON is not supported"}];

--#[json-54]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A DISTINCT aggregate over a value of type JSON is not supported"}];

--#[json-55]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="Comparing a value of type JSON is not supported"}];

--#[json-56]
SELECT `count`(`element_at`(`transform`(ARRAY(`t`.`col_string`), `j` -> CASE WHEN `j` IS NULL OR `json_array_length`(('[' || `j`) || ']') = 1 AND `json_array_length`(('[' || `j`) || ',0]') = 2 THEN `j` ELSE `raise_error`('The text of JSON(...) is not JSON text') END), 1)) AS `c` FROM `default`.`T_ALL_TYPES` AS `t`;

--#[json-57]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="MIN of a value of type JSON is not supported"}];

--#[json-58]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION, message="A join side with more than one FROM item, such as a FROM item after an unnested collection, is not supported yet"}];
