package com.matreshka.video_converter_worker.internal.adapters;

import com.matreshka.video_converter_worker.internal.configs.S3Properties;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BucketConfigTest {

    private final BucketConfig config = new BucketConfig();

    @Test
    void rejectsMissingRegion() {
        assertThatThrownBy(() -> config.s3Client(new S3Properties()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void buildsClientForConfiguredRegion() {
        S3Properties props = new S3Properties();
        props.setRegion("eu-central-1");
        props.setEndpoint("http://localhost:9000");
        props.setAccessKey("key");
        props.setSecretKey("secret");

        try (S3Client client = config.s3Client(props)) {
            assertThat(client.serviceClientConfiguration().region()).isEqualTo(Region.EU_CENTRAL_1);
        }
    }
}
