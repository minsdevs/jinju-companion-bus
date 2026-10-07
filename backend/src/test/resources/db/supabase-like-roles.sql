-- 테스트 DB를 Supabase와 비슷하게 만든다: Data API 역할(anon·authenticated)이 있고,
-- 새로 만든 스키마·테이블 권한이 이 역할들에 자동으로 주어지는 가장 나쁜 경우를 흉내 낸다.
-- migration 뒤에도 이 역할들이 jinjubus에 접근할 수 없어야 한다(SchemaMigrationTests).
CREATE ROLE anon NOLOGIN;
CREATE ROLE authenticated NOLOGIN;
ALTER DEFAULT PRIVILEGES GRANT USAGE ON SCHEMAS TO anon, authenticated;
ALTER DEFAULT PRIVILEGES GRANT ALL ON TABLES TO anon, authenticated;
ALTER DEFAULT PRIVILEGES GRANT ALL ON SEQUENCES TO anon, authenticated;
