-- A path step ([n] or .field) on a computed value: a function call, CASE, COALESCE or an array constructor, rather
-- than a column. Redshift applies a path step only to a column or a FROM alias, so it reads the value through a
-- derived table (#286).

-- An index on a column, for comparison.
--#[computed-path-00]
SELECT T."array"[1] AS v FROM T;

--#[computed-path-01]
SELECT split(c, '|')[1] AS v FROM T;

--#[computed-path-02]
SELECT (CASE WHEN a THEN T."array" ELSE T."array" END)[0] AS v FROM T;

--#[computed-path-03]
SELECT COALESCE(T."array", [1])[0] AS v FROM T;

--#[computed-path-04]
SELECT [1, 2, 3][1] AS v FROM T;

--#[computed-path-05]
SELECT c FROM T WHERE split(c, '|')[0] = 'a';

--#[computed-path-06]
SELECT c FROM T ORDER BY split(c, '|')[0];

-- The same path in the SELECT list and GROUP BY.
--#[computed-path-07]
SELECT split(c, '|')[0] AS k, COUNT(*) AS n FROM T GROUP BY split(c, '|')[0];

-- Grouped by the column the path reads: on Redshift the path also becomes a grouping key, which doesn't change the
-- groups.
--#[computed-path-08]
SELECT split(c, '|')[0] AS k FROM T GROUP BY c;

--#[computed-path-09]
SELECT MAX(split(c, '|')[0]) AS m FROM T;

--#[computed-path-10]
SELECT t1.b FROM T AS t1 JOIN T AS t2 ON split(t2.c, '|')[0] = t1.c;

-- A path whose value holds another path: one derived table per level on Redshift.
--#[computed-path-11]
SELECT split(split(c, '|')[0], ',')[1] AS v FROM T;

-- A field after an index on a computed array.
--#[computed-path-12]
SELECT [{'k': b}][0].k AS v FROM T;

--#[computed-path-13]
SELECT upper(split(c, '|')[0]) AS v FROM T;

--#[computed-path-14]
SELECT x.v FROM (SELECT split(c, '|')[0] AS v FROM T) AS x;

-- A negative index finds no element; it is an error on every SQL target.
--#[computed-path-15]
SELECT split(c, '|')[-1] AS v FROM T;

-- A non-literal index: Trino and DuckDB only support integer literals.
--#[computed-path-16]
SELECT split(c, '|')[b] AS v FROM T;

-- Redshift can't read a value computed from two FROM items through one derived table.
--#[computed-path-17]
SELECT split(t1.c || t2.c, '|')[0] AS v FROM T AS t1, T AS t2;

-- Redshift can't read a value computed from an outer query's variable through a derived table.
--#[computed-path-18]
SELECT t1.b FROM T AS t1 WHERE EXISTS (SELECT 1 FROM T AS t2 WHERE split(t1.c, '|')[0] = t2.c);

-- Outside an aggregate in a query that aggregates without GROUP BY.
--#[computed-path-19]
SELECT [1, 2][0] AS v, COUNT(*) AS n FROM T;
