package com.example.hiring.service;

import com.example.hiring.model.GenerateWebhookRequest;
import com.example.hiring.model.GenerateWebhookResponse;
import com.example.hiring.model.SubmitRequest;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class WebhookService {
    private static final Logger logger = LoggerFactory.getLogger(WebhookService.class);

    private final RestTemplate restTemplate;

    @Value("${hiring.generateWebhookUrl}")
    private String generateWebhookUrl;

    @Value("${hiring.testWebhookUrl}")
    private String testWebhookUrl;

    @Value("${hiring.name}")
    private String name;

    @Value("${hiring.regNo}")
    private String regNo;

    @Value("${hiring.email}")
    private String email;

    public WebhookService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    // Runs after bean creation (startup)
    @PostConstruct
    public void startFlow() {
        try {
            logger.info("Starting webhook flow (no controller required).");

            // 1) Create request body
            GenerateWebhookRequest req = new GenerateWebhookRequest(name, regNo, email);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<GenerateWebhookRequest> entity = new HttpEntity<>(req, headers);

            logger.info("Posting to generateWebhook endpoint: {}", generateWebhookUrl);
            ResponseEntity<GenerateWebhookResponse> responseEntity =
                    restTemplate.postForEntity(generateWebhookUrl, entity, GenerateWebhookResponse.class);

            if (responseEntity.getStatusCode() != HttpStatus.OK && responseEntity.getStatusCode() != HttpStatus.CREATED) {
                logger.error("generateWebhook returned non-OK status: {}", responseEntity.getStatusCode());
                logger.error("Response body: {}", responseEntity.getBody());
                return;
            }

            GenerateWebhookResponse gwResponse = responseEntity.getBody();
            if (gwResponse == null || gwResponse.getWebhook() == null || gwResponse.getAccessToken() == null) {
                logger.error("Invalid response from generateWebhook: {}", gwResponse);
                return;
            }

            logger.info("Received webhook URL and accessToken.");
            logger.info("webhook: {}", gwResponse.getWebhook());
            logger.info("accessToken: [REDACTED]");

            // 2) Solve the SQL problem and prepare finalQuery
            String finalQuery = buildFinalSqlQuery();
            logger.info("Built final SQL query to submit (first 300 chars):\n{}", finalQuery.length() > 300 ? finalQuery.substring(0, 300) + "..." : finalQuery);

            // 3) Submit finalQuery to testWebhookUrl with Authorization header = accessToken
            SubmitRequest submitReq = new SubmitRequest(finalQuery);
            HttpHeaders submitHeaders = new HttpHeaders();
            submitHeaders.setContentType(MediaType.APPLICATION_JSON);

            // The instructions said: "Authorization: <accessToken>" so we set header value to accessToken directly.
            submitHeaders.set("Authorization", gwResponse.getAccessToken());

            HttpEntity<SubmitRequest> submitEntity = new HttpEntity<>(submitReq, submitHeaders);

            logger.info("Posting finalQuery to testWebhook endpoint: {}", testWebhookUrl);
            ResponseEntity<String> submitResp = restTemplate.exchange(testWebhookUrl, HttpMethod.POST, submitEntity, String.class);

            logger.info("Submission response status: {}", submitResp.getStatusCode());
            logger.info("Submission response body: {}", submitResp.getBody());
        } catch (Exception ex) {
            logger.error("Error during webhook flow", ex);
        }
    }

    /**
     * Constructs the final SQL query for Question 1 (odd regNo).
     * This is the query string that will be posted as the 'finalQuery'.
     */
    private String buildFinalSqlQuery() {
        // MySQL style final query (this string is what the challenge expects).
        return "SELECT p.AMOUNT AS SALARY,\n" +
               "       CONCAT(e.FIRST_NAME, ' ', e.LAST_NAME) AS NAME,\n" +
               "       TIMESTAMPDIFF(YEAR, e.DOB, CURDATE()) AS AGE,\n" +
               "       d.DEPARTMENT_NAME AS DEPARTMENT_NAME\n" +
               "FROM PAYMENTS p\n" +
               "JOIN EMPLOYEE e ON p.EMP_ID = e.EMP_ID\n" +
               "JOIN DEPARTMENT d ON e.DEPARTMENT = d.DEPARTMENT_ID\n" +
               "WHERE DAY(p.PAYMENT_TIME) <> 1\n" +
               "  AND p.AMOUNT = (\n" +
               "    SELECT MAX(AMOUNT)\n" +
               "    FROM PAYMENTS\n" +
               "    WHERE DAY(PAYMENT_TIME) <> 1\n" +
               ");";
    }
}
