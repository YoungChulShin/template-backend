CREATE DATABASE IF NOT EXISTS member CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS commerce CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS member_go CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS commerce_go CHARACTER SET utf8mb4;

CREATE USER IF NOT EXISTS 'member'@'%' IDENTIFIED BY 'member-local';
CREATE USER IF NOT EXISTS 'commerce'@'%' IDENTIFIED BY 'commerce-local';
CREATE USER IF NOT EXISTS 'member_go'@'%' IDENTIFIED BY 'member';
CREATE USER IF NOT EXISTS 'commerce_go'@'%' IDENTIFIED BY 'commerce';

GRANT ALL PRIVILEGES ON member.* TO 'member'@'%';
GRANT ALL PRIVILEGES ON commerce.* TO 'commerce'@'%';
GRANT ALL PRIVILEGES ON `member\_go`.* TO 'member_go'@'%';
GRANT ALL PRIVILEGES ON `commerce\_go`.* TO 'commerce_go'@'%';
