# Java/Spring Boot 코딩 규칙

## 필수 인자의 null 검사

생성자와 메서드에서 필수 인자의 `null`을 검사하고 `IllegalArgumentException`을 던질 때는 Spring Core의 `org.springframework.util.Assert.notNull`을 사용한다. 메시지에는 어떤 값이 필요한지 명시한다.

```java
Assert.notNull(value, "Phone number is required");
```
