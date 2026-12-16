--#[select-alias-00]
SELECT "T"."col_bool", "T"."col_int16", "T"."col_int32", "T"."col_int64", "T"."col_float32", "T"."col_float64", "T"."col_decimal", "T"."col_string", "T"."col_char", "T"."col_date", "T"."col_time", "T"."col_timez", "T"."col_timestamp", "T"."col_timestampz", "T"."col_blob", "T"."col_clob", "T"."col_list", "T"."col_list_string", "T"."col_bag", "T"."col_struct_simple", "T"."col_struct_nested", "T"."col_map_str_key", "T"."col_map_float_key", "T"."col_any" FROM "default"."T_ALL_TYPES" AS "T";

--#[select-alias-01]
SELECT "T"."col_struct_nested"."level1_col_struct"."level2_col_int", "T"."col_struct_simple"."level1_col_string" FROM "default"."T_ALL_TYPES" AS "T";

--#[select-alias-02]
SELECT "T"."col_int32" AS "Col_Int32" FROM "default"."T_ALL_TYPES" AS "T";

--#[select-alias-03]
SELECT "T"."col_int32" AS "renamed" FROM "default"."T_ALL_TYPES" AS "T";

--#[select-alias-04]
SELECT "T"."col_int32" + 1 AS "col_int32" FROM "default"."T_ALL_TYPES" AS "T";

--#[select-alias-05]
SELECT CAST("T"."col_int32" AS BIGINT) AS "col_int32" FROM "default"."T_ALL_TYPES" AS "T";

--#[select-alias-06]
SELECT "T"."col_map_str_key"['k'] AS "k" FROM "default"."T_ALL_TYPES" AS "T";

--#[select-alias-07]
SELECT "t"."a""b", "t"."c`d", "t"."s""t"."u""v" FROM "default"."T_QUOTED_FIELDS" AS "t";

--#[select-alias-08]
SELECT "t1"."a", "t2"."a" FROM "default"."T" AS "t1" INNER JOIN "default"."T" AS "t2" ON true;

--#[select-alias-09]
SELECT element_at("t"."a", 1)."field_x" AS "field_x" FROM "default"."EXCLUDE_T_NESTED_LIST" AS "t";

--#[select-alias-11]
SELECT CAST("T"."col_struct_simple"."level1_col_int" AS BIGINT) AS "level1_col_int" FROM "default"."T_ALL_TYPES" AS "T";

-- --#[select-alias-10] skipped: Trino rejects a path on an open value ("Trino path expression must be on a ROW or MAP type, found DYNAMIC")
