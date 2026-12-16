-- A SELECT item prints its `AS` alias only when the target would not give the column the same name without it.

--#[select-alias-00]
-- SELECT * expands to one item per column; each alias matches the column name
SELECT * FROM T_ALL_TYPES AS T;

--#[select-alias-01]
-- nested struct fields are named after their last field
SELECT T.col_struct_nested.level1_col_struct.level2_col_int, T.col_struct_simple.level1_col_string FROM T_ALL_TYPES AS T;

--#[select-alias-02]
-- an alias that differs from the column name only in case is kept
SELECT T.col_int32 AS "Col_Int32" FROM T_ALL_TYPES AS T;

--#[select-alias-03]
-- an alias that differs from the column name is kept
SELECT T.col_int32 AS renamed FROM T_ALL_TYPES AS T;

--#[select-alias-04]
-- an expression keeps its alias
SELECT T.col_int32 + 1 AS col_int32 FROM T_ALL_TYPES AS T;

--#[select-alias-05]
-- a CAST keeps its alias
SELECT CAST(T.col_int32 AS INT8) AS col_int32 FROM T_ALL_TYPES AS T;

--#[select-alias-06]
-- a string subscript into a map keeps its alias
SELECT T.col_map_str_key['k'] AS k FROM T_ALL_TYPES AS T;

--#[select-alias-07]
-- delimited names with quote characters match after unquoting
SELECT t."a""b", t."c`d", t."s""t"."u""v" FROM T_QUOTED_FIELDS AS t;

--#[select-alias-08]
-- the same column name from two tables: both items keep the name a, with or without the alias
SELECT t1.a, t2.a FROM T AS t1, T AS t2;

--#[select-alias-09]
-- a field after an index is named after the path text on Spark and gets a generated name on Trino, so it keeps its alias
SELECT t.a[0].field_x AS field_x FROM EXCLUDE_T_NESTED_LIST AS t;

--#[select-alias-10]
-- a mixed-case regular field step on an open value prints unquoted, so it keeps its alias on Redshift and DuckDB
SELECT T.col_any.MdsDate AS "MdsDate" FROM T_ALL_TYPES AS T;

--#[select-alias-11]
-- a CAST over a nested field keeps the field's name on Redshift only
SELECT CAST(T.col_struct_simple.level1_col_int AS INT8) AS level1_col_int FROM T_ALL_TYPES AS T;
